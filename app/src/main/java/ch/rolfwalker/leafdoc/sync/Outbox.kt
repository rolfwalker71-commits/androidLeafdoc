package ch.rolfwalker.leafdoc.sync

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.Upload
import androidx.compose.ui.graphics.vector.ImageVector
import ch.rolfwalker.leafdoc.api.ApiDates
import ch.rolfwalker.leafdoc.api.ApiDocument
import ch.rolfwalker.leafdoc.api.PdfEditMode
import ch.rolfwalker.leafdoc.api.PdfEditOperation
import ch.rolfwalker.leafdoc.api.UploadMetadata
import ch.rolfwalker.leafdoc.api.intArray
import ch.rolfwalker.leafdoc.api.intValue
import ch.rolfwalker.leafdoc.store.Doc
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A local change that still has to be sent to the server. */
@Serializable
sealed class OutboxPayload {
    /** `baseFields`: values of the changed fields at the time of editing (base for the 3-way merge) */
    @Serializable @SerialName("patch")
    data class Patch(val docId: Int, val fields: Map<String, JsonElement>, val baseModified: Long?, val baseFields: Map<String, JsonElement>?) : OutboxPayload()
    @Serializable @SerialName("bulk")
    data class Bulk(val ids: List<Int>, val method: String, val parameters: Map<String, JsonElement>) : OutboxPayload()
    @Serializable @SerialName("upload")
    data class Upload(val fileName: String, val stagedFile: String, val metadata: UploadMetadata) : OutboxPayload()
    @Serializable @SerialName("addNote")
    data class AddNote(val docId: Int, val text: String) : OutboxPayload()
    @Serializable @SerialName("deleteNote")
    data class DeleteNote(val docId: Int, val noteId: Int) : OutboxPayload()
    @Serializable @SerialName("delete")
    data class Delete(val docId: Int) : OutboxPayload()
    @Serializable @SerialName("editPdf")
    data class EditPdf(val docId: Int, val operations: List<PdfEditOperation>, val mode: PdfEditMode) : OutboxPayload()
    @Serializable @SerialName("trash")
    data class Trash(val action: String, val ids: List<Int>) : OutboxPayload()
}

enum class OutboxStatus(val raw: String) {
    PENDING("pending"), FAILED("failed"), CONFLICT("conflict");
    companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } ?: PENDING }
}

data class OutboxItem(
    val id: String,
    val createdAt: Long,
    val payload: OutboxPayload,
    val summary: String,
    val docId: Int?,
    val status: OutboxStatus,
    val errorText: String?,
    val serverSnapshot: ApiDocument?,
) {
    val icon: ImageVector
        get() = when (payload) {
            is OutboxPayload.Patch -> Icons.Filled.Edit
            is OutboxPayload.Bulk -> Icons.Filled.Layers
            is OutboxPayload.Upload -> Icons.Filled.Upload
            is OutboxPayload.AddNote, is OutboxPayload.DeleteNote -> Icons.Filled.StickyNote2
            is OutboxPayload.Delete, is OutboxPayload.Trash -> Icons.Filled.Delete
            is OutboxPayload.EditPdf -> Icons.Filled.ContentCopy
        }
}

enum class ConflictResolution { KEEP_MINE, USE_SERVER }

/**
 * Field-level merge of local changes with the server state (3-way: base, local, server).
 * A conflict only arises when the server changed the same field to something else. Tags and custom fields are merged.
 */
object FieldMerge {
    private fun cfArray(list: List<Pair<Int, JsonElement?>>): JsonElement =
        JsonArray(list.map { JsonObject(mapOf("field" to JsonPrimitive(it.first), "value" to (it.second ?: JsonNull))) })

    /** API-shaped values of a server document */
    fun values(d: ApiDocument): Map<String, JsonElement> = mapOf(
        "title" to JsonPrimitive(d.title),
        "tags" to JsonArray(d.tags.map { JsonPrimitive(it) }),
        "correspondent" to (d.correspondent?.let { JsonPrimitive(it) } ?: JsonNull),
        "document_type" to (d.documentType?.let { JsonPrimitive(it) } ?: JsonNull),
        "storage_path" to (d.storagePath?.let { JsonPrimitive(it) } ?: JsonNull),
        "archive_serial_number" to (d.archiveSerialNumber?.let { JsonPrimitive(it) } ?: JsonNull),
        "created" to (ApiDates.parseDay(d.created)?.let { JsonPrimitive(ApiDates.dateString(it)) } ?: JsonNull),
        "custom_fields" to cfArray((d.customFields ?: emptyList()).map { it.field to it.value }),
    )

    /** API-shaped values of a local document */
    fun values(d: Doc): Map<String, JsonElement> = mapOf(
        "title" to JsonPrimitive(d.title),
        "tags" to JsonArray(d.tags.map { JsonPrimitive(it) }),
        "correspondent" to (d.correspondent?.let { JsonPrimitive(it) } ?: JsonNull),
        "document_type" to (d.documentType?.let { JsonPrimitive(it) } ?: JsonNull),
        "storage_path" to (d.storagePath?.let { JsonPrimitive(it) } ?: JsonNull),
        "archive_serial_number" to (d.asn?.let { JsonPrimitive(it) } ?: JsonNull),
        "created" to JsonPrimitive(ApiDates.dateString(d.created)),
        "custom_fields" to cfArray(d.customFields.map { it.field to it.value }),
    )

    private fun tagSet(v: JsonElement?): Set<Int> = v.intArray?.toSet() ?: emptySet()

    private fun cfMap(v: JsonElement?): Map<Int, JsonElement> {
        val out = LinkedHashMap<Int, JsonElement>()
        (v as? JsonArray)?.forEach { e -> (e as? JsonObject)?.let { o -> o["field"].intValue?.let { f -> out[f] = o["value"] ?: JsonNull } } }
        return out
    }

    private fun differs(a: JsonElement?, b: JsonElement?) = (a ?: JsonNull) != (b ?: JsonNull)

    /** Did the server set one of the changed fields to a different value (neither base nor our new value)? */
    fun hasConflict(mine: Map<String, JsonElement>, base: Map<String, JsonElement>, server: ApiDocument): Boolean {
        val sv = values(server)
        for ((k, m) in mine) {
            val b = base[k]; val s = sv[k]
            when (k) {
                "tags" -> continue   // tags are merged, never a conflict
                "custom_fields" -> {
                    val mm = cfMap(m); val bm = cfMap(b); val sm = cfMap(s)
                    for (id in mm.keys + bm.keys) if (differs(mm[id], bm[id]) && differs(sm[id], bm[id]) && differs(sm[id], mm[id])) return true
                }
                else -> if (differs(s, b) && differs(s, m)) return true
            }
        }
        return false
    }

    /** Merges local changes onto the current server state: tags and custom fields only where we changed them. */
    fun merged(mine: Map<String, JsonElement>, base: Map<String, JsonElement>, server: ApiDocument): Map<String, JsonElement> {
        val sv = values(server)
        val out = mine.toMutableMap()
        mine["tags"]?.let { m ->
            val added = tagSet(m) - tagSet(base["tags"]); val removed = tagSet(base["tags"]) - tagSet(m)
            out["tags"] = JsonArray(((tagSet(sv["tags"]) + added) - removed).sorted().map { JsonPrimitive(it) })
        }
        mine["custom_fields"]?.let { m ->
            val mm = cfMap(m); val bm = cfMap(base["custom_fields"])
            val result = cfMap(sv["custom_fields"]).toMutableMap()
            for (id in mm.keys + bm.keys) if (differs(mm[id], bm[id])) { val v = mm[id]; if (v != null) result[id] = v else result.remove(id) }
            out["custom_fields"] = cfArray(result.keys.sorted().map { it to result[it] })
        }
        return out
    }
}
