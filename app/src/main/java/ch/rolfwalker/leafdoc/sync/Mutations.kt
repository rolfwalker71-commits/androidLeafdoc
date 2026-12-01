package ch.rolfwalker.leafdoc.sync

import ch.rolfwalker.leafdoc.api.ApiDates
import ch.rolfwalker.leafdoc.api.PdfEditMode
import ch.rolfwalker.leafdoc.api.PdfEditOperation
import ch.rolfwalker.leafdoc.api.UploadMetadata
import ch.rolfwalker.leafdoc.api.isNull
import ch.rolfwalker.leafdoc.api.jsonInts
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.store.CFValue
import ch.rolfwalker.leafdoc.store.Doc
import ch.rolfwalker.leafdoc.store.DocNote
import ch.rolfwalker.leafdoc.store.PdfTools
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

// Changes are always offline-first: apply locally, put into the queue, send if online.

/** Applies a change locally and queues it for the server. Several changes to the same document are combined. */
fun SyncEngine.edit(id: Int, summary: String, fields: Map<String, JsonElement>, local: (Doc) -> Doc) {
    val doc = library.doc(id) ?: return
    val base = doc.modified
    // Values of the affected fields BEFORE the change = base for the later 3-way merge
    val before = FieldMerge.values(doc).filterKeys { it in fields.keys }
    db.write(local(doc))

    val existing = db.outbox().lastOrNull { it.docId == id }
    val p = existing?.payload
    if (existing != null && existing.status == OutboxStatus.PENDING && p is OutboxPayload.Patch) {
        val f = p.fields.toMutableMap().apply { putAll(fields) }
        val merged = (p.baseFields ?: emptyMap()).toMutableMap()
        for ((k, v) in before) if (k !in merged) merged[k] = v
        val newSummary = if (existing.summary.contains(summary)) existing.summary else existing.summary + ", " + summary
        db.updateOutbox(existing.copy(payload = p.copy(fields = f, baseFields = merged), summary = newSummary))
        refreshLocal(listOf(id))
        flushSoon()
    } else {
        enqueue(OutboxPayload.Patch(id, fields, base, before), summary, id)
    }
}

fun SyncEngine.setTitle(id: Int, title: String) = edit(id, L("Titel"), mapOf("title" to JsonPrimitive(title))) { it.copy(title = title) }
fun SyncEngine.setTags(id: Int, tags: List<Int>) = edit(id, L("Tags"), mapOf("tags" to jsonInts(tags))) { it.copy(tags = tags) }
fun SyncEngine.setCorrespondent(id: Int, c: Int?) = edit(id, L("Korrespondent"), mapOf("correspondent" to (c?.let { JsonPrimitive(it) } ?: JsonNull))) { it.copy(correspondent = c) }
fun SyncEngine.setType(id: Int, t: Int?) = edit(id, L("Dokumenttyp"), mapOf("document_type" to (t?.let { JsonPrimitive(it) } ?: JsonNull))) { it.copy(documentType = t) }
fun SyncEngine.setStoragePath(id: Int, p: Int?) = edit(id, L("Speicherpfad"), mapOf("storage_path" to (p?.let { JsonPrimitive(it) } ?: JsonNull))) { it.copy(storagePath = p) }
fun SyncEngine.setCreated(id: Int, ms: Long) = edit(id, L("Datum"), mapOf("created" to JsonPrimitive(ApiDates.dateString(ms)))) { it.copy(created = ms) }
fun SyncEngine.setAsn(id: Int, asn: Int?) = edit(id, L("ASN"), mapOf("archive_serial_number" to (asn?.let { JsonPrimitive(it) } ?: JsonNull))) { it.copy(asn = asn) }

/** Sets the value of a custom field (null removes the field). */
fun SyncEngine.setCustomField(id: Int, field: Int, value: JsonElement?) {
    val doc = library.doc(id) ?: return
    val list = doc.customFields.filter { it.field != field }.toMutableList()
    if (!value.isNull) list += CFValue(field, value)
    val payload = JsonArray(list.map { JsonObject(mapOf("field" to JsonPrimitive(it.field), "value" to (it.value ?: JsonNull))) })
    val name = library.field(field)?.name ?: L("Feld")
    edit(id, name, mapOf("custom_fields" to payload)) { it.copy(customFields = list) }
}

fun SyncEngine.toggleFavorite(id: Int) {
    val d = library.doc(id) ?: return
    db.setLocal(id) { it.copy(isFavorite = !d.isFavorite) }
    refreshLocal(listOf(id))
    if (settings.pinFavorites) reload()
}

fun SyncEngine.addNote(id: Int, text: String) {
    val doc = library.doc(id) ?: return
    if (text.isBlank()) return
    db.write(doc.copy(notes = doc.notes + DocNote(-(System.currentTimeMillis() / 1000).toInt(), text, System.currentTimeMillis(), L("Ich"))))
    enqueue(OutboxPayload.AddNote(id, text), L("Notiz"), id)
}

fun SyncEngine.deleteNote(id: Int, noteId: Int) {
    val doc = library.doc(id) ?: return
    db.write(doc.copy(notes = doc.notes.filter { it.id != noteId }))
    if (noteId > 0) enqueue(OutboxPayload.DeleteNote(id, noteId), L("Notiz gelöscht"), id) else refreshLocal(listOf(id))
}

fun SyncEngine.deleteDocument(id: Int) {
    db.deleteDocuments(listOf(id)); files.removeAll(id); thumbs.invalidate(id)
    library.remove(listOf(id))
    enqueue(OutboxPayload.Delete(id), L("Dokument löschen"), null)
}

// ---- several documents ----

fun SyncEngine.bulkTags(ids: List<Int>, add: List<Int> = emptyList(), remove: List<Int> = emptyList()) {
    for (id in ids) {
        val d = library.doc(id) ?: continue
        db.write(d.copy(tags = d.tags.filter { it !in remove } + add.filter { it !in d.tags }))
    }
    enqueue(OutboxPayload.Bulk(ids, "modify_tags", mapOf("add_tags" to jsonInts(add), "remove_tags" to jsonInts(remove))), L("Tags für %d Dokumente", ids.size), null)
    refreshLocal(ids)
}

fun SyncEngine.bulkCorrespondent(ids: List<Int>, c: Int?) {
    for (id in ids) library.doc(id)?.let { db.write(it.copy(correspondent = c)) }
    enqueue(OutboxPayload.Bulk(ids, "set_correspondent", mapOf("correspondent" to (c?.let { JsonPrimitive(it) } ?: JsonNull))), L("Korrespondent für %d Dokumente", ids.size), null)
    refreshLocal(ids)
}

fun SyncEngine.bulkType(ids: List<Int>, t: Int?) {
    for (id in ids) library.doc(id)?.let { db.write(it.copy(documentType = t)) }
    enqueue(OutboxPayload.Bulk(ids, "set_document_type", mapOf("document_type" to (t?.let { JsonPrimitive(it) } ?: JsonNull))), L("Typ für %d Dokumente", ids.size), null)
    refreshLocal(ids)
}

fun SyncEngine.bulkDelete(ids: List<Int>) {
    db.deleteDocuments(ids); ids.forEach { files.removeAll(it); thumbs.invalidate(it) }
    library.remove(ids)
    enqueue(OutboxPayload.Bulk(ids, "delete", emptyMap()), L("%d Dokumente löschen", ids.size), null)
}

fun SyncEngine.bulkMerge(ids: List<Int>, deleteOriginals: Boolean = false) =
    enqueue(OutboxPayload.Bulk(ids, "merge", mapOf("delete_originals" to JsonPrimitive(deleteOriginals))), L("%d Dokumente zusammenführen", ids.size), null)

fun SyncEngine.bulkPin(ids: List<Int>, pinned: Boolean) {
    for (id in ids) db.setLocal(id) { it.copy(pinned = pinned) }
    reload()
    if (pinned) scope.launchSafe { refreshOfflineFiles() }
}

// ---- upload and PDF editing ----

/** Stages a file and queues the upload (sent right away when online). */
fun SyncEngine.upload(file: File, fileName: String, metadata: UploadMetadata) {
    val staged = UUID.randomUUID().toString() + "-" + fileName.replace("/", "-")
    file.copyTo(files.staging(staged), overwrite = true)
    enqueue(OutboxPayload.Upload(fileName, staged, metadata), L("Upload: %s", metadata.title ?: fileName), null)
}

fun SyncEngine.upload(data: ByteArray, fileName: String, metadata: UploadMetadata) {
    val staged = UUID.randomUUID().toString() + "-" + fileName.replace("/", "-")
    files.write(data, files.staging(staged))
    enqueue(OutboxPayload.Upload(fileName, staged, metadata), L("Upload: %s", metadata.title ?: fileName), null)
}

/** Queues page operations. They run on the server (edit_pdf). With a single result the local copy is adjusted right away. */
fun SyncEngine.editPdf(docId: Int, operations: List<PdfEditOperation>, mode: PdfEditMode, title: String) {
    val outputs = operations.map { it.doc }.toSet()
    if (outputs.size == 1 && mode != PdfEditMode.NEW_DOCUMENTS && files.hasFile(docId)) {
        val out = File(files.root, "files/$docId.edit")
        val pages = runCatching { PdfTools.rearrange(files.fileFor(docId), out, operations) }.getOrDefault(0)
        if (pages > 0) {
            out.renameTo(files.fileFor(docId))
            thumbs.invalidate(docId)
            library.doc(docId)?.let { db.write(it.copy(pageCount = pages)) }
        } else out.delete()
    }
    enqueue(OutboxPayload.EditPdf(docId, operations, mode), L("Seiten bearbeitet: %s", title), docId)
}

fun CoroutineScope.launchSafe(block: suspend () -> Unit) = launch { runCatching { block() } }
