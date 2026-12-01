package ch.rolfwalker.leafdoc.api

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import ch.rolfwalker.leafdoc.store.Pdf
import ch.rolfwalker.leafdoc.store.PdfTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

/** In-memory "server" with sample data. Behaves like Paperless-ngx (incl. server-side PDF editing), so the app can be tried without a server. */
class DemoApi(private val ctx: Context) : PaperlessApi {
    private val lock = Mutex()
    private var tagsList = DemoData.tags().toMutableList()
    private var corrList = DemoData.correspondents().toMutableList()
    private var typeList = DemoData.documentTypes().toMutableList()
    private var pathList = DemoData.storagePaths().toMutableList()
    private val docs = DemoData.documents().associateBy { it.id }.toMutableMap()
    private val pdfs = HashMap<Int, ByteArray>()
    private val trashed = mutableListOf<Pair<ApiDocument, String>>()
    private val uploadTasks = mutableListOf<ApiTask>()
    private var nextDocId = 1000
    private var nextMetaId = 100
    private var nextNoteId = 1

    private val accents = listOf(Color.rgb(255, 59, 48), Color.rgb(88, 86, 214), Color.rgb(48, 176, 199), Color.rgb(162, 132, 94), Color.rgb(255, 45, 85),
        Color.rgb(142, 142, 147), Color.rgb(0, 122, 255), Color.rgb(52, 199, 89), Color.rgb(175, 82, 222), Color.rgb(255, 149, 0))

    private suspend fun pause() = delay(80)
    private fun now() = OffsetDateTime.now().toString()

    // ---- login ----

    override suspend fun login(username: String, password: String) = "demo-token"
    override suspend fun ping() = "3.2.1 (Demo)"

    // ---- metadata ----

    override suspend fun tags(): List<ApiTag> { pause(); return lock.withLock { tagsList.map { t -> t.copy(documentCount = docs.values.count { t.id in it.tags }) } } }
    override suspend fun correspondents(): List<ApiCorrespondent> { pause(); return lock.withLock { corrList.map { c -> c.copy(documentCount = docs.values.count { it.correspondent == c.id }) } } }
    override suspend fun documentTypes(): List<ApiDocumentType> { pause(); return lock.withLock { typeList.map { t -> t.copy(documentCount = docs.values.count { it.documentType == t.id }) } } }
    override suspend fun storagePaths(): List<ApiStoragePath> { pause(); return lock.withLock { pathList.toList() } }
    override suspend fun customFields(): List<ApiCustomField> { pause(); return DemoData.customFields() }
    override suspend fun savedViews(): List<ApiSavedView> { pause(); return DemoData.savedViews() }

    override suspend fun createTag(name: String, color: String?, parent: Int?): ApiTag { pause(); return lock.withLock { ApiTag(++nextMetaId, name, color ?: "#888888", isInboxTag = false, parent = parent).also { tagsList += it } } }
    override suspend fun createCorrespondent(name: String): ApiCorrespondent { pause(); return lock.withLock { ApiCorrespondent(++nextMetaId, name).also { corrList += it } } }
    override suspend fun createDocumentType(name: String): ApiDocumentType { pause(); return lock.withLock { ApiDocumentType(++nextMetaId, name).also { typeList += it } } }

    override suspend fun deleteMetadata(kind: MetadataKind, id: Int) {
        pause()
        lock.withLock {
            when (kind) {
                MetadataKind.TAG -> { tagsList.removeAll { it.id == id }; docs.replaceAll { _, d -> d.copy(tags = d.tags - id) } }
                MetadataKind.CORRESPONDENT -> { corrList.removeAll { it.id == id }; docs.replaceAll { _, d -> if (d.correspondent == id) d.copy(correspondent = null) else d } }
                MetadataKind.DOCUMENT_TYPE -> { typeList.removeAll { it.id == id }; docs.replaceAll { _, d -> if (d.documentType == id) d.copy(documentType = null) else d } }
                MetadataKind.STORAGE_PATH -> { pathList.removeAll { it.id == id }; docs.replaceAll { _, d -> if (d.storagePath == id) d.copy(storagePath = null) else d } }
            }
        }
    }

    // ---- documents ----

    override suspend fun documents(modifiedAfter: Long?, progress: (Int, Int) -> Unit): Pair<List<ApiDocument>, List<Int>> {
        pause()
        val all = lock.withLock { docs.values.sortedBy { it.id } }
        val list = all.filter { d -> modifiedAfter == null || (ApiDates.parse(d.modified) ?: 0) > modifiedAfter }
        progress(list.size, list.size)
        return list to all.map { it.id }
    }

    override suspend fun document(id: Int): ApiDocument { pause(); return lock.withLock { docs[id] } ?: throw ApiError.NotFound() }

    override suspend fun patchDocument(id: Int, fields: Map<String, JsonElement>): ApiDocument {
        pause()
        return lock.withLock {
            var d = docs[id] ?: throw ApiError.NotFound()
            for ((k, v) in fields) d = when (k) {
                "title" -> d.copy(title = v.stringValue ?: d.title)
                "correspondent" -> d.copy(correspondent = v.intValue)
                "document_type" -> d.copy(documentType = v.intValue)
                "storage_path" -> d.copy(storagePath = v.intValue)
                "tags" -> d.copy(tags = v.intArray ?: d.tags)
                "archive_serial_number" -> d.copy(archiveSerialNumber = v.intValue)
                "created" -> d.copy(created = v.stringValue ?: d.created)
                "custom_fields" -> d.copy(customFields = (v as? JsonArray)?.mapNotNull { item ->
                    val o = item as? JsonObject ?: return@mapNotNull null
                    o["field"].intValue?.let { ApiCustomFieldValue(it, o["value"]) }
                })
                else -> d
            }
            d = d.copy(modified = now())
            docs[id] = d
            d
        }
    }

    override suspend fun bulkEdit(ids: List<Int>, method: String, parameters: Map<String, JsonElement>) {
        pause()
        when (method) {
            "add_tag" -> parameters["tag"].intValue?.let { t -> mutate(ids) { if (t in it.tags) it else it.copy(tags = it.tags + t) } }
            "remove_tag" -> parameters["tag"].intValue?.let { t -> mutate(ids) { it.copy(tags = it.tags - t) } }
            "modify_tags" -> {
                val add = parameters["add_tags"].intArray ?: emptyList(); val rem = parameters["remove_tags"].intArray ?: emptyList()
                mutate(ids) { d -> d.copy(tags = d.tags.filter { it !in rem } + add.filter { it !in d.tags }) }
            }
            "set_correspondent" -> { val c = parameters["correspondent"].intValue; mutate(ids) { it.copy(correspondent = c) } }
            "set_document_type" -> { val c = parameters["document_type"].intValue; mutate(ids) { it.copy(documentType = c) } }
            "set_storage_path" -> { val c = parameters["storage_path"].intValue; mutate(ids) { it.copy(storagePath = c) } }
            "delete" -> ids.forEach { deleteDocument(it) }
            "reprocess" -> mutate(ids) { it }
            "rotate" -> { val deg = parameters["degrees"].intValue ?: 90; ids.forEach { store(it, PdfTools.rotateAll(pdf(it), deg)) } }
            "delete_pages" -> ids.firstOrNull()?.let { store(it, PdfTools.deletePages(pdf(it), parameters["pages"].intArray ?: emptyList())) }
            "merge" -> merge(ids, parameters["delete_originals"].boolValue ?: false)
            "edit_pdf", "split" -> ids.firstOrNull()?.let { id ->
                val ops = (parameters["operations"] as? JsonArray)?.mapNotNull { item ->
                    val o = item as? JsonObject ?: return@mapNotNull null
                    o["page"].intValue?.let { PdfEditOperation(it, o["rotate"].intValue ?: 0, o["doc"].intValue ?: 0) }
                } ?: emptyList()
                applyEdit(id, ops, parameters["delete_original"].boolValue ?: false, parameters["update_document"].boolValue ?: false)
            }
            else -> throw ApiError.Http(400, "Methode $method im Demo-Modus nicht unterstützt")
        }
    }

    override suspend fun deleteDocument(id: Int) { lock.withLock { docs.remove(id)?.let { trashed += it to now() } } }

    override suspend fun file(id: Int, original: Boolean): ByteArray { pause(); if (lock.withLock { docs[id] } == null) throw ApiError.NotFound(); return pdf(id) }

    override suspend fun thumbnail(id: Int): ByteArray {
        if (lock.withLock { docs[id] } == null) throw ApiError.NotFound()
        val data = pdf(id)
        return withContext(Dispatchers.IO) {
            val tmp = File.createTempFile("thumb", ".pdf", ctx.cacheDir)
            try { tmp.writeBytes(data); Pdf.render(tmp, 0, 360)?.let { Pdf.png(it) } ?: ByteArray(0) } finally { tmp.delete() }
        }
    }

    override suspend fun upload(file: File, fileName: String, metadata: UploadMetadata): String {
        pause()
        var data = withContext(Dispatchers.IO) { file.readBytes() }
        if (PdfTools.pageCount(data) == 0) BitmapFactory.decodeByteArray(data, 0, data.size)?.let { data = DemoPdf.fromImage(it) }
        val pages = PdfTools.pageCount(data).coerceAtLeast(1)
        return lock.withLock {
            val id = ++nextDocId
            val inbox = tagsList.firstOrNull { it.isInboxTag == true }?.id
            val title = metadata.title ?: fileName.substringBeforeLast('.')
            val nextAsn = (docs.values.mapNotNull { it.archiveSerialNumber }.maxOrNull() ?: 1000) + 1
            docs[id] = ApiDocument(id, title, "", metadata.correspondent, metadata.documentType, metadata.storagePath,
                metadata.tags.ifEmpty { listOfNotNull(inbox) }, metadata.created ?: LocalDate.now().toString(), now(), now(),
                metadata.archiveSerialNumber ?: nextAsn, fileName, pages, emptyList(), null)
            pdfs[id] = data
            val taskId = UUID.randomUUID().toString()
            uploadTasks.add(0, ApiTask(uploadTasks.size + 10, taskId, fileName, now(), now(), "file", "SUCCESS", "Success. New document id $id created", false, "$id"))
            taskId
        }
    }

    override suspend fun suggestions(id: Int): ApiSuggestions {
        pause()
        val d = lock.withLock { docs[id] } ?: throw ApiError.NotFound()
        return ApiSuggestions(listOfNotNull(d.correspondent), d.tags.filter { it != 1 }, listOfNotNull(d.documentType), listOfNotNull(d.storagePath), emptyList())
    }

    override suspend fun nextAsn(): Int = lock.withLock { (docs.values.mapNotNull { it.archiveSerialNumber }.maxOrNull() ?: 1000) + 1 }

    override suspend fun search(query: String): List<ApiDocument> {
        pause()
        val q = query.lowercase()
        return lock.withLock { docs.values.filter { (it.title + " " + (it.content ?: "")).lowercase().contains(q) }.sortedByDescending { it.created } }
    }

    override suspend fun documentIds(rules: List<ApiFilterRule>): List<Int>? = null

    // ---- notes, share links ----

    override suspend fun addNote(id: Int, text: String): List<ApiNote> {
        pause()
        return lock.withLock {
            val d = docs[id] ?: throw ApiError.NotFound()
            val notes = (d.notes ?: emptyList()) + ApiNote(++nextNoteId, text, now(), ApiUserRef(1, "rolf"))
            docs[id] = d.copy(notes = notes, modified = now())
            notes
        }
    }

    override suspend fun deleteNote(docId: Int, noteId: Int): List<ApiNote> {
        pause()
        return lock.withLock {
            val d = docs[docId] ?: throw ApiError.NotFound()
            val notes = (d.notes ?: emptyList()).filter { it.id != noteId }
            docs[docId] = d.copy(notes = notes, modified = now())
            notes
        }
    }

    override suspend fun createShareLink(docId: Int, expiration: Long?, archive: Boolean): String {
        pause()
        return "https://demo.paperless.example/share/" + UUID.randomUUID().toString().replace("-", "").take(12)
    }

    // ---- system ----

    override suspend fun tasks(): List<ApiTask> {
        pause()
        val n = OffsetDateTime.now()
        val base = listOf(
            ApiTask(1, "t1", "Sammelscan_03-10.pdf", n.toString(), null, "file", "STARTED", null, false),
            ApiTask(2, "t2", "Police_Hausrat_2027.pdf", n.minusHours(2).toString(), n.minusMinutes(118).toString(), "file", "SUCCESS", "Success. New document id 2 created", false),
            ApiTask(3, "t3", "duplikat.pdf", n.minusDays(1).toString(), n.minusDays(1).plusMinutes(2).toString(), "file", "FAILURE", "Duplikat von Dokument #1198", false),
        )
        return lock.withLock { uploadTasks.toList() } + base
    }

    override suspend fun trash(): List<ApiTrashItem> {
        pause()
        return lock.withLock { trashed.map { (d, at) -> ApiTrashItem(d.id, d.title, d.created, d.correspondent, d.documentType, d.tags, d.pageCount, at) } }
    }

    override suspend fun trashAction(action: String, ids: List<Int>) {
        pause()
        lock.withLock {
            for (id in ids) {
                val i = trashed.indexOfFirst { it.first.id == id }
                if (i < 0) continue
                val item = trashed.removeAt(i)
                if (action == "restore") docs[id] = item.first
            }
        }
    }

    // ---- helpers ----

    private suspend fun mutate(ids: List<Int>, f: (ApiDocument) -> ApiDocument) = lock.withLock {
        for (id in ids) docs[id]?.let { docs[id] = f(it).copy(modified = now()) }
    }

    private suspend fun pdf(id: Int): ByteArray {
        lock.withLock { pdfs[id] }?.let { return it }
        val d = lock.withLock { docs[id] } ?: return ByteArray(0)
        val c = d.correspondent?.let { cid -> lock.withLock { corrList.firstOrNull { it.id == cid } } }
        val accent = accents[((c?.id ?: 1) - 1) % accents.size]
        val data = withContext(Dispatchers.Default) {
            DemoPdf.make(d.title, c?.name ?: "Unbekannt", "8000 Zürich", accent, d.pageCount ?: 1,
                d.customFields?.firstOrNull { it.field == 1 }?.value.numberValue, ApiDates.parseDay(d.created)?.toLocalDate() ?: LocalDate.now(), d.id)
        }
        lock.withLock { pdfs[id] = data }
        return data
    }

    private suspend fun store(id: Int, data: ByteArray) {
        val pages = PdfTools.pageCount(data)
        lock.withLock { pdfs[id] = data }
        mutate(listOf(id)) { it.copy(pageCount = pages) }
    }

    private suspend fun merge(ids: List<Int>, deleteOriginals: Boolean) {
        val out = PdfTools.merge(ids.map { pdf(it) })
        lock.withLock {
            val first = ids.firstOrNull()?.let { docs[it] } ?: return
            val id = ++nextDocId
            docs[id] = first.copy(id = id, title = first.title + " (zusammengeführt)", modified = now(), added = now(), archiveSerialNumber = null,
                pageCount = PdfTools.pageCount(out), notes = emptyList())
            pdfs[id] = out
            if (deleteOriginals) for (i in ids) docs.remove(i)?.let { trashed += it to now() }
        }
    }

    private suspend fun applyEdit(id: Int, ops: List<PdfEditOperation>, deleteOriginal: Boolean, update: Boolean) {
        val outputs = PdfTools.split(pdf(id), ops)
        if (outputs.isEmpty()) return
        val source = lock.withLock { docs[id] } ?: throw ApiError.NotFound()
        val remaining = outputs.toMutableList()
        if (update) store(id, remaining.removeAt(0))
        lock.withLock {
            remaining.forEachIndexed { i, out ->
                val nid = ++nextDocId
                docs[nid] = source.copy(id = nid, title = if (outputs.size > 1) "${source.title} (Teil ${i + 2})" else source.title, content = "",
                    modified = now(), added = now(), archiveSerialNumber = null, pageCount = PdfTools.pageCount(out), notes = emptyList())
                pdfs[nid] = out
            }
            if (deleteOriginal && !update) docs.remove(id)?.let { trashed += it to now() }
        }
    }

    /** For testing conflict resolution: simulate a change "on the server". */
    suspend fun simulateRemoteEdit(id: Int) = mutate(listOf(id)) { it.copy(title = it.title + " (Web geändert)") }
}

private fun Long.toLocalDate(): LocalDate = java.time.Instant.ofEpochMilli(this).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
