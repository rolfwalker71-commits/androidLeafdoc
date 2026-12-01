package ch.rolfwalker.leafdoc.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// Wire models of the Paperless-ngx REST API (version 9). Dates stay ISO strings; ApiDates converts them.

val ApiJson = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true; isLenient = true; encodeDefaults = true }

// ---- JSON values (JSONValue on iOS) ----

val JsonElement?.isNull: Boolean get() = this == null || this is JsonNull
val JsonElement?.stringValue: String?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
val JsonElement?.intValue: Int?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { p -> p.longOrNull?.toInt() ?: p.doubleOrNull?.toInt() ?: p.content.toIntOrNull() }
val JsonElement?.boolValue: Boolean?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.booleanOrNull ?: (it.content == "true") }
val JsonElement?.intArray: List<Int>?
    get() = (this as? JsonArray)?.mapNotNull { it.intValue }
/** Number from amount fields like "CHF89.90" or 89.9 */
val JsonElement?.numberValue: Double?
    get() {
        val p = this as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        if (!p.isString) return p.doubleOrNull
        return p.content.filter { it.isDigit() || it == '.' || it == '-' }.toDoubleOrNull()
    }

fun jsonOf(v: String?): JsonElement = v?.let { JsonPrimitive(it) } ?: JsonNull
fun jsonOf(v: Int?): JsonElement = v?.let { JsonPrimitive(it) } ?: JsonNull
fun jsonOf(v: Boolean): JsonElement = JsonPrimitive(v)
fun jsonInts(v: Collection<Int>): JsonElement = JsonArray(v.map { JsonPrimitive(it) })
fun jsonObj(vararg pairs: Pair<String, JsonElement>): JsonObject = JsonObject(mapOf(*pairs))

@Serializable
data class ApiPage<T>(val count: Int = 0, val next: String? = null, val results: List<T> = emptyList(), val all: List<Int>? = null)

@Serializable
data class ApiCustomFieldValue(val field: Int, val value: JsonElement? = null)

@Serializable
data class ApiUserRef(val id: Int? = null, val username: String? = null)

@Serializable
data class ApiNote(val id: Int, val note: String = "", val created: String? = null, val user: ApiUserRef? = null)

@Serializable
data class ApiDocument(
    val id: Int,
    val title: String = "",
    val content: String? = null,
    val correspondent: Int? = null,
    @SerialName("document_type") val documentType: Int? = null,
    @SerialName("storage_path") val storagePath: Int? = null,
    val tags: List<Int> = emptyList(),
    val created: String? = null,
    val modified: String? = null,
    val added: String? = null,
    @SerialName("archive_serial_number") val archiveSerialNumber: Int? = null,
    @SerialName("original_file_name") val originalFileName: String? = null,
    @SerialName("page_count") val pageCount: Int? = null,
    val notes: List<ApiNote>? = null,
    @SerialName("custom_fields") val customFields: List<ApiCustomFieldValue>? = null,
)

@Serializable
data class ApiTag(
    val id: Int,
    val name: String,
    val color: String? = null,
    @SerialName("text_color") val textColor: String? = null,
    @SerialName("is_inbox_tag") val isInboxTag: Boolean? = null,
    val parent: Int? = null,
    @SerialName("document_count") val documentCount: Int? = null,
)

@Serializable
data class ApiCorrespondent(val id: Int, val name: String, @SerialName("document_count") val documentCount: Int? = null)

@Serializable
data class ApiDocumentType(val id: Int, val name: String, @SerialName("document_count") val documentCount: Int? = null)

@Serializable
data class ApiStoragePath(val id: Int, val name: String, val path: String? = null, @SerialName("document_count") val documentCount: Int? = null)

@Serializable
data class ApiCustomField(
    val id: Int,
    val name: String,
    @SerialName("data_type") val dataType: String = "string",
    @SerialName("extra_data") val extraData: JsonElement? = null,
) {
    /** Select options (v7+: objects with id/label, earlier plain strings) */
    val selectOptions: List<Pair<String, String>>
        get() {
            val arr = ((extraData as? JsonObject)?.get("select_options") as? JsonArray) ?: return emptyList()
            return arr.mapNotNull { v ->
                when (v) {
                    is JsonPrimitive -> if (v is JsonNull) null else v.content to v.content
                    is JsonObject -> (v["id"].stringValue ?: "") to (v["label"].stringValue ?: "")
                    else -> null
                }
            }
        }
}

@Serializable
data class ApiFilterRule(@SerialName("rule_type") val ruleType: Int, val value: String? = null)

@Serializable
data class ApiSavedView(
    val id: Int,
    val name: String,
    @SerialName("show_on_dashboard") val showOnDashboard: Boolean? = null,
    @SerialName("show_in_sidebar") val showInSidebar: Boolean? = null,
    @SerialName("sort_field") val sortField: String? = null,
    @SerialName("sort_reverse") val sortReverse: Boolean? = null,
    @SerialName("filter_rules") val filterRules: List<ApiFilterRule> = emptyList(),
)

@Serializable
data class ApiTask(
    val id: Int,
    @SerialName("task_id") val taskId: String? = null,
    @SerialName("task_file_name") val taskFileName: String? = null,
    @SerialName("date_created") val dateCreated: String? = null,
    @SerialName("date_done") val dateDone: String? = null,
    val type: String? = null,
    val status: String? = null,
    val result: String? = null,
    val acknowledged: Boolean? = null,
    @SerialName("related_document") val relatedDocument: String? = null,
)

@Serializable
data class ApiShareLink(val id: Int, val slug: String, val document: Int? = null)

@Serializable
data class ApiSuggestions(
    val correspondents: List<Int>? = null,
    val tags: List<Int>? = null,
    @SerialName("document_types") val documentTypes: List<Int>? = null,
    @SerialName("storage_paths") val storagePaths: List<Int>? = null,
    val dates: List<String>? = null,
) {
    val hasContent: Boolean get() = !correspondents.isNullOrEmpty() || !documentTypes.isNullOrEmpty() || !tags.isNullOrEmpty()
}

@Serializable
data class ApiTrashItem(
    val id: Int,
    val title: String = "",
    val created: String? = null,
    val correspondent: Int? = null,
    @SerialName("document_type") val documentType: Int? = null,
    val tags: List<Int>? = null,
    @SerialName("page_count") val pageCount: Int? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
)

@Serializable
data class UploadMetadata(
    val title: String? = null,
    /** yyyy-MM-dd */
    val created: String? = null,
    val correspondent: Int? = null,
    val documentType: Int? = null,
    val storagePath: Int? = null,
    val tags: List<Int> = emptyList(),
    val archiveSerialNumber: Int? = null,
)

@Serializable
enum class MetadataKind(val path: String) { TAG("tags"), CORRESPONDENT("correspondents"), DOCUMENT_TYPE("document_types"), STORAGE_PATH("storage_paths") }

/** One page operation for `edit_pdf` (source page → output document). */
@Serializable
data class PdfEditOperation(val page: Int, val rotate: Int, val doc: Int)

@Serializable
enum class PdfEditMode { NEW_VERSION, NEW_DOCUMENTS, REPLACE }

sealed class ApiError(message: String) : Exception(message) {
    class InvalidUrl : ApiError("Die Server-Adresse ist ungültig.")
    class Unauthorized : ApiError("Anmeldung abgelehnt. Prüfe Benutzername, Passwort oder Token.")
    class Http(val code: Int, val body: String) : ApiError("Server-Fehler $code. ${body.take(200)}")
    class Offline : ApiError("Keine Verbindung zum Server.")
    class Decoding(detail: String) : ApiError("Antwort konnte nicht gelesen werden: $detail")
    class NotFound : ApiError("Nicht gefunden.")
    class Other(text: String) : ApiError(text)

    /** Localized text: the German messages are keys of the iOS catalog. */
    val text: String
        get() = when (this) {
            is InvalidUrl, is Unauthorized, is Offline, is NotFound -> ch.rolfwalker.leafdoc.core.L(message ?: "")
            is Http -> ch.rolfwalker.leafdoc.core.L("Server-Fehler %d. %s", code, body.take(200))
            else -> message ?: ""
        }
}

val Throwable.userText: String get() = (this as? ApiError)?.text ?: localizedMessage ?: toString()

/** ISO date handling like APICoding on iOS. */
object ApiDates {
    private val dateOnly = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /** "2026-10-01", "2026-10-01T07:12:00.123456+02:00", "…Z" → epoch ms (local midnight for date-only). */
    fun parse(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        return runCatching {
            if (s.length == 10) LocalDate.parse(s).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            else OffsetDateTime.parse(s).toInstant().toEpochMilli()
        }.recoverCatching { Instant.parse(s).toEpochMilli() }.getOrNull()
    }

    /** Paperless "created" is a calendar date: keep the date, not the instant. */
    fun parseDay(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        return runCatching { LocalDate.parse(s.take(10)).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull() ?: parse(s)
    }

    fun dateString(ms: Long): String = dateOnly.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate())
    fun iso(ms: Long): String = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toOffsetDateTime())
}
