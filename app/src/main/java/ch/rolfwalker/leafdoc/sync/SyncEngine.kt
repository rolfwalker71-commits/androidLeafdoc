package ch.rolfwalker.leafdoc.sync

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.rolfwalker.leafdoc.api.ApiDocument
import ch.rolfwalker.leafdoc.api.ApiError
import ch.rolfwalker.leafdoc.api.PaperlessApi
import ch.rolfwalker.leafdoc.api.userText
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.core.Prefs
import ch.rolfwalker.leafdoc.store.Doc
import ch.rolfwalker.leafdoc.store.FileStore
import ch.rolfwalker.leafdoc.store.LibraryStore
import ch.rolfwalker.leafdoc.store.LocalDatabase
import ch.rolfwalker.leafdoc.store.OfflineState
import ch.rolfwalker.leafdoc.store.ThumbnailLoader
import ch.rolfwalker.leafdoc.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private class OutboxConflict(val server: ApiDocument) : Exception()

/** Keeps local stock and server in step: send the outbox, load metadata and delta, detect deletions, download offline files. */
class SyncEngine(
    val ctx: Context,
    val accountId: String,
    val api: PaperlessApi,
    val db: LocalDatabase,
    val files: FileStore,
    val library: LibraryStore,
    val network: NetworkMonitor,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val thumbs = ThumbnailLoader(files, api)

    var isSyncing by mutableStateOf(false); private set
    var statusText by mutableStateOf(""); private set
    var progress by mutableStateOf<Float?>(null); private set
    var lastSync by mutableStateOf<Long?>(Prefs.long("lastSync.$accountId").takeIf { it > 0 }); private set
    var lastError by mutableStateOf<String?>(null); private set
    /** Result of the last successful sync, e.g. «12 geändert · 0 gelöscht · 3 gesendet» */
    var lastSummary by mutableStateOf(""); private set
    /** Number of documents whose PDF is on the device */
    var offlineCount by mutableStateOf(0); private set
    /** Progress while downloading offline files */
    var offlineProgress by mutableStateOf<Pair<Int, Int>?>(null); private set
    var outbox by mutableStateOf<List<OutboxItem>>(emptyList()); private set
    var settings by mutableStateOf(SyncSettings.load(accountId))
    /** Bumped when files change (storage display) */
    var fileRevision by mutableStateOf(0); private set

    fun updateSettings(change: (SyncSettings) -> SyncSettings) {
        settings = change(settings)
        settings.save(accountId)
    }

    private var downloading = false
    var flushing = false; private set

    val pendingCount: Int get() = outbox.size
    val conflicts: List<OutboxItem> get() = outbox.filter { it.status == OutboxStatus.CONFLICT }
    val pendingDocIds: Set<Int> get() = outbox.mapNotNull { it.docId }.toSet()

    init {
        reloadNow()
        network.onReconnect = { scope.launch { sync() } }
    }

    // ---- local view ----

    private fun decorate(docs: List<Doc>, pending: Set<Int>, cached: Set<Int>, wanted: Set<Int>): List<Doc> = docs.map { d ->
        d.copy(
            offline = when { d.pinned || d.id in wanted -> OfflineState.PINNED; d.id in cached -> OfflineState.CACHED; else -> OfflineState.REMOTE },
            hasPendingChanges = d.id in pending,
        )
    }

    private fun autoPinnedIds(snap: LocalDatabase.Snapshot): Set<Int> {
        val s = settings
        if (s.pinAll) return snap.docs.map { it.id }.toSet()
        val inbox = snap.tags.filter { it.isInbox }.map { it.id }.toSet()
        val cutoff = if (s.recentDays > 0) System.currentTimeMillis() - s.recentDays * 86_400_000L else null
        val pinTags = s.pinTagIds.toSet()
        return snap.docs.filter { d ->
            (s.pinInbox && d.tags.any { it in inbox }) || (s.pinFavorites && d.isFavorite) || (cutoff != null && d.added >= cutoff) ||
                (pinTags.isNotEmpty() && d.tags.any { it in pinTags })
        }.map { it.id }.toSet()
    }

    private suspend fun loadSnapshot(): LocalDatabase.Snapshot = withContext(Dispatchers.IO) {
        val items = db.outbox()
        val snap = db.snapshot()
        val cached = files.cachedIds()
        val pending = items.mapNotNull { it.docId }.toSet()
        withContext(Dispatchers.Main) { outbox = items; offlineCount = cached.intersect(snap.docs.map { it.id }.toSet()).size }
        snap.copy(docs = decorate(snap.docs, pending, cached, autoPinnedIds(snap)))
    }

    private var reloadJob: Job? = null

    /** Reloads everything from the database in the background. */
    fun reload(): Job {
        reloadJob?.cancel()
        return scope.launch {
            val snap = loadSnapshot()
            library.load(snap)
            fileRevision++
            Widgets.refresh(ctx)
        }.also { reloadJob = it }
    }

    /** Synchronous reload (start of a session). */
    fun reloadNow() {
        val items = db.outbox()
        outbox = items
        val snap = db.snapshot()
        val cached = files.cachedIds()
        offlineCount = cached.intersect(snap.docs.map { it.id }.toSet()).size
        library.load(snap.copy(docs = decorate(snap.docs, items.mapNotNull { it.docId }.toSet(), cached, autoPinnedIds(snap))))
    }

    /** After a local change: refresh the outbox and the touched documents right away. */
    internal fun refreshLocal(ids: Collection<Int>) {
        outbox = db.outbox()
        val pending = pendingDocIds
        val cached = files.cachedIds()
        val changed = ids.mapNotNull { db.doc(it) }.map { d ->
            val prev = library.doc(d.id)
            d.copy(
                offline = if (d.pinned) OfflineState.PINNED else prev?.offline ?: if (d.id in cached) OfflineState.CACHED else OfflineState.REMOTE,
                hasPendingChanges = d.id in pending,
            )
        }
        library.update(changed)
    }

    // ---- sync ----

    suspend fun sync(manual: Boolean = false) {
        if (isSyncing) return
        if (!network.isOnline) { lastError = if (manual) L("Offline: kein Abgleich möglich.") else null; return }
        isSyncing = true; lastError = null; progress = null
        try {
            statusText = L("Änderungen senden…")
            val sent = flush(retryFailed = manual)

            statusText = L("Stammdaten laden…")
            coroutineScope {
                val t = async { api.tags() }; val c = async { api.correspondents() }; val ty = async { api.documentTypes() }
                val p = async { api.storagePaths() }; val f = async { api.customFields() }; val v = async { runCatching { api.savedViews() }.getOrDefault(emptyList()) }
                val tags = t.await(); val corr = c.await(); val types = ty.await(); val paths = p.await(); val fields = f.await(); val views = v.await()
                withContext(Dispatchers.IO) { db.replaceMetadata(tags, corr, types, paths, fields, views) }
            }

            val (pulled, removed) = pullDocuments()
            lastSummary = L("%d geändert · %d gelöscht · %d gesendet", pulled, removed, sent)
            val now = System.currentTimeMillis()
            lastSync = now
            Prefs.set("lastSync.$accountId", now)
            library.load(loadSnapshot())
            InboxNotifier.evaluate(ctx, library.inboxDocs, accountId, settings.notifyInbox) { library.correspondent(it)?.name }
            refreshOfflineFiles()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError = e.userText
        } finally {
            isSyncing = false; statusText = ""; progress = null
        }
        reload()
    }

    private suspend fun pullDocuments(): Pair<Int, Int> {
        statusText = L("Dokumente laden…")
        // Without local documents (e.g. after a cache reset) always load everything.
        val since = if (withContext(Dispatchers.IO) { db.allDocumentIds() }.isEmpty()) null else lastSync?.minus(300_000)
        val (docs, allIds) = api.documents(since) { done, total ->
            scope.launch { progress = if (total > 0) done.toFloat() / total else null; statusText = L("Dokumente %d von %d…", done, total) }
        }
        val pending = pendingDocIds
        return withContext(Dispatchers.IO) {
            db.upsert(docs.filter { it.id !in pending })
            val local = db.allDocumentIds()
            var removed = 0
            if (allIds.isNotEmpty() || local.isEmpty()) {
                val gone = local - allIds.toSet()
                if (gone.isNotEmpty()) { db.deleteDocuments(gone); gone.forEach { files.removeAll(it); thumbs.invalidate(it) } }
                removed = gone.size
            }
            docs.size to removed
        }
    }

    // ---- offline files ----

    suspend fun refreshOfflineFiles() {
        if (!network.isOnline || downloading) return
        downloading = true
        try {
            val wanted = library.docs.filter { it.offline == OfflineState.PINNED && !files.hasFile(it.id) }
            val total = wanted.size
            var done = 0
            // Three PDFs at a time. If interrupted (background, network loss) the next sync continues.
            while (done < total && network.isOnline) {
                val chunk = wanted.subList(done, minOf(done + 3, total))
                coroutineScope { chunk.map { d -> async { runCatching { ensureFile(d.id, silent = true) } } }.awaitAll() }
                done += chunk.size
                offlineProgress = done to total
                statusText = L("Offline laden %d/%d…", done, total)
                progress = done.toFloat() / maxOf(total, 1)
                if (done % 12 == 0) reload()
            }
            // With «all offline» also preload all thumbnails (small, so the grid is filled right away)
            if (settings.pinAll && network.isOnline) {
                val missing = library.docs.filter { !files.hasThumb(it.id) }
                var i = 0
                while (i < missing.size && network.isOnline) {
                    val chunk = missing.subList(i, minOf(i + 8, missing.size))
                    coroutineScope { chunk.map { d -> async { thumbs.image(d.id, true) } }.awaitAll() }
                    i += chunk.size
                }
            }
            withContext(Dispatchers.IO) { evictIfNeeded() }
        } finally {
            downloading = false; offlineProgress = null
        }
        reload()
    }

    suspend fun ensureFile(id: Int, silent: Boolean = false): File {
        val f = files.fileFor(id)
        if (f.exists()) return f
        if (!network.isOnline) throw ApiError.Offline()
        val data = api.file(id, original = false)
        withContext(Dispatchers.IO) { files.write(data, f) }
        if (!silent) reload()
        return f
    }

    fun evictIfNeeded() {
        val limit = settings.maxCacheMB.toLong() * 1_000_000
        if (settings.pinAll || files.bytes("files") <= limit) return
        val pinned = library.docs.filter { it.offline == OfflineState.PINNED }.map { it.id }.toSet()
        val candidates = (files.cachedIds() - pinned).sortedBy { files.fileFor(it).lastModified() }
        for (id in candidates) {
            files.removeFile(id)
            if (files.bytes("files") <= limit * 9 / 10) break
        }
    }

    fun setPinned(id: Int, pinned: Boolean) {
        db.setLocal(id) { it.copy(pinned = pinned) }
        refreshLocal(listOf(id))
        reload()
        if (pinned) scope.launch { runCatching { ensureFile(id) }; reload() }
    }

    // ---- outbox ----

    fun enqueue(payload: OutboxPayload, summary: String, docId: Int?) {
        db.enqueue(payload, summary, docId)
        refreshLocal(listOfNotNull(docId))
        flushSoon()
    }

    fun flushSoon() {
        if (!network.isOnline) return
        scope.launch { flush() }
    }

    suspend fun flush(retryFailed: Boolean = false): Int {
        if (flushing || !network.isOnline) return 0
        flushing = true
        var sent = 0
        var needsPull = false
        try {
            val items = withContext(Dispatchers.IO) { db.outbox() }
            val blocked = mutableSetOf<Int>()
            for (item0 in items) {
                var item = item0
                val did = item.docId
                if (did != null && did in blocked) continue
                if (item.status == OutboxStatus.CONFLICT) { item.docId?.let { blocked += it }; continue }
                if (item.status == OutboxStatus.FAILED && !retryFailed) { item.docId?.let { blocked += it }; continue }
                try {
                    needsPull = execute(item) || needsPull
                    db.removeOutbox(item.id)
                    sent++
                } catch (c: OutboxConflict) {
                    item = item.copy(status = OutboxStatus.CONFLICT, serverSnapshot = c.server, errorText = L("Auf dem Server wurde das Dokument inzwischen geändert."))
                    db.updateOutbox(item)
                    item.docId?.let { blocked += it }
                } catch (e: ApiError.Offline) {
                    break
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    item = item.copy(status = OutboxStatus.FAILED, errorText = e.userText)
                    db.updateOutbox(item)
                    item.docId?.let { blocked += it }
                }
            }
        } finally { flushing = false }
        reload()
        if (needsPull) { runCatching { pullDocuments() }; reload() }
        return sent
    }

    /** Sends one change. Returns `true` if documents must be reloaded afterwards. */
    private suspend fun execute(item: OutboxItem): Boolean = when (val p = item.payload) {
        is OutboxPayload.Patch -> {
            var send = p.fields
            if (p.baseFields != null || p.baseModified != null) {
                val server = api.document(p.docId)
                if (p.baseFields != null) {
                    // Field-level: only real overlaps are conflicts, the rest is merged.
                    if (FieldMerge.hasConflict(p.fields, p.baseFields, server)) throw OutboxConflict(server)
                    send = FieldMerge.merged(p.fields, p.baseFields, server)
                } else {
                    val sm = ch.rolfwalker.leafdoc.api.ApiDates.parse(server.modified)
                    if (sm != null && p.baseModified != null && sm > p.baseModified + 1000) throw OutboxConflict(server)
                }
            }
            val updated = api.patchDocument(p.docId, send)
            withContext(Dispatchers.IO) { db.upsert(listOf(updated)) }
            false
        }
        is OutboxPayload.Bulk -> {
            api.bulkEdit(p.ids, p.method, p.parameters)
            if (p.method != "delete") for (id in p.ids.take(50)) runCatching { api.document(id) }.getOrNull()?.let { d -> withContext(Dispatchers.IO) { db.upsert(listOf(d)) } }
            p.method == "merge" || p.method == "split"
        }
        is OutboxPayload.Upload -> {
            val f = files.staging(p.stagedFile)
            if (!f.exists()) throw ApiError.Other(L("Die Datei ist nicht mehr vorhanden."))
            api.upload(f, p.fileName, p.metadata)
            f.delete()
            true
        }
        is OutboxPayload.AddNote -> {
            api.addNote(p.docId, p.text)
            runCatching { api.document(p.docId) }.getOrNull()?.let { d -> withContext(Dispatchers.IO) { db.upsert(listOf(d)) } }
            false
        }
        is OutboxPayload.DeleteNote -> {
            api.deleteNote(p.docId, p.noteId)
            runCatching { api.document(p.docId) }.getOrNull()?.let { d -> withContext(Dispatchers.IO) { db.upsert(listOf(d)) } }
            false
        }
        is OutboxPayload.Delete -> { api.deleteDocument(p.docId); false }
        is OutboxPayload.EditPdf -> {
            // update_document is only allowed for exactly one output document.
            val multi = p.operations.map { it.doc }.toSet().size > 1
            val params = mapOf(
                "operations" to kotlinx.serialization.json.JsonArray(p.operations.map {
                    ch.rolfwalker.leafdoc.api.jsonObj("page" to kotlinx.serialization.json.JsonPrimitive(it.page), "rotate" to kotlinx.serialization.json.JsonPrimitive(it.rotate), "doc" to kotlinx.serialization.json.JsonPrimitive(it.doc))
                }),
                "delete_original" to kotlinx.serialization.json.JsonPrimitive(multi && p.mode == ch.rolfwalker.leafdoc.api.PdfEditMode.REPLACE),
                "update_document" to kotlinx.serialization.json.JsonPrimitive(!multi && p.mode != ch.rolfwalker.leafdoc.api.PdfEditMode.NEW_DOCUMENTS),
                "include_metadata" to kotlinx.serialization.json.JsonPrimitive(true),
            )
            api.bulkEdit(listOf(p.docId), "edit_pdf", params)
            files.removeAll(p.docId); thumbs.invalidate(p.docId)
            runCatching { api.document(p.docId) }.getOrNull()?.let { d -> withContext(Dispatchers.IO) { db.upsert(listOf(d)) } }
            true
        }
        is OutboxPayload.Trash -> { api.trashAction(p.action, p.ids); p.action == "restore" }
    }

    // ---- conflicts ----

    fun resolve(item: OutboxItem, resolution: ConflictResolution) {
        when (resolution) {
            ConflictResolution.KEEP_MINE -> {
                var i = item
                val p = i.payload
                val snap = i.serverSnapshot
                if (p is OutboxPayload.Patch && snap != null) {
                    // Server state as the new base: afterwards our change only overwrites our own fields.
                    val server = FieldMerge.values(snap)
                    i = i.copy(payload = p.copy(baseModified = ch.rolfwalker.leafdoc.api.ApiDates.parse(snap.modified), baseFields = server.filterKeys { it in p.fields.keys }))
                }
                db.updateOutbox(i.copy(status = OutboxStatus.PENDING, errorText = null, serverSnapshot = null))
                reload()
                flushSoon()
            }
            ConflictResolution.USE_SERVER -> {
                item.serverSnapshot?.let { db.upsert(listOf(it)) }
                db.removeOutbox(item.id)
                reload()
            }
        }
    }

    fun discard(item: OutboxItem) {
        (item.payload as? OutboxPayload.Upload)?.let { files.staging(it.stagedFile).delete() }
        db.removeOutbox(item.id)
        reload()
    }

    fun retry(item: OutboxItem) {
        db.updateOutbox(item.copy(status = OutboxStatus.PENDING, errorText = null))
        reload(); flushSoon()
    }

    fun close() { network.onReconnect = null }
}
