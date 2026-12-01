package ch.rolfwalker.leafdoc.api

import kotlinx.serialization.json.JsonElement

/** The server. `LiveApi` talks to Paperless-ngx, `DemoApi` serves local sample data. */
interface PaperlessApi {
    suspend fun login(username: String, password: String): String
    suspend fun ping(): String

    // Metadata
    suspend fun tags(): List<ApiTag>
    suspend fun correspondents(): List<ApiCorrespondent>
    suspend fun documentTypes(): List<ApiDocumentType>
    suspend fun storagePaths(): List<ApiStoragePath>
    suspend fun customFields(): List<ApiCustomField>
    suspend fun savedViews(): List<ApiSavedView>
    suspend fun createTag(name: String, color: String?, parent: Int?): ApiTag
    suspend fun createCorrespondent(name: String): ApiCorrespondent
    suspend fun createDocumentType(name: String): ApiDocumentType
    suspend fun deleteMetadata(kind: MetadataKind, id: Int)

    // Documents
    suspend fun documents(modifiedAfter: Long?, progress: (Int, Int) -> Unit): Pair<List<ApiDocument>, List<Int>>
    suspend fun document(id: Int): ApiDocument
    suspend fun patchDocument(id: Int, fields: Map<String, JsonElement>): ApiDocument
    suspend fun bulkEdit(ids: List<Int>, method: String, parameters: Map<String, JsonElement>)
    suspend fun deleteDocument(id: Int)
    suspend fun file(id: Int, original: Boolean): ByteArray
    suspend fun thumbnail(id: Int): ByteArray
    suspend fun upload(file: java.io.File, fileName: String, metadata: UploadMetadata): String
    suspend fun suggestions(id: Int): ApiSuggestions
    suspend fun nextAsn(): Int
    suspend fun search(query: String): List<ApiDocument>
    /** IDs of all documents a saved view matches. `null` if the rules can't be expressed on the server. */
    suspend fun documentIds(rules: List<ApiFilterRule>): List<Int>?

    // Notes, share links
    suspend fun addNote(id: Int, text: String): List<ApiNote>
    suspend fun deleteNote(docId: Int, noteId: Int): List<ApiNote>
    suspend fun createShareLink(docId: Int, expiration: Long?, archive: Boolean): String

    // System
    suspend fun tasks(): List<ApiTask>
    suspend fun trash(): List<ApiTrashItem>
    suspend fun trashAction(action: String, ids: List<Int>)
}

/** Saved views (filter rules) → query parameters of the documents API (mapping of the Paperless-ngx frontend). Unknown types → null. */
object SavedViewQuery {
    fun items(rules: List<ApiFilterRule>): List<Pair<String, String>>? {
        val out = LinkedHashMap<String, MutableList<String>>()
        fun add(k: String, v: String) { out.getOrPut(k) { mutableListOf() } += v }
        for (r in rules) {
            val v = r.value ?: ""
            val key = when (r.ruleType) {
                0 -> "title__icontains"; 1 -> "content__icontains"; 2 -> "archive_serial_number"; 3 -> "correspondent__id"
                4 -> "document_type__id"; 5 -> "is_in_inbox"; 6 -> "tags__id__all"; 7 -> "is_tagged"; 8 -> "created__date__lt"
                9 -> "created__date__gt"; 10 -> "created__year"; 11 -> "created__month"; 12 -> "created__day"; 13 -> "added__date__lt"
                14 -> "added__date__gt"; 15 -> "modified__date__lt"; 16 -> "modified__date__gt"; 17 -> "tags__id__none"
                18 -> "archive_serial_number__isnull"; 19 -> "title_content"; 20 -> "query"; 21 -> "more_like_id"; 22 -> "tags__id__in"
                23 -> "archive_serial_number__gt"; 24 -> "archive_serial_number__lt"; 25 -> "storage_path__id"; 26 -> "correspondent__id__in"
                27 -> "document_type__id__in"; 28 -> "storage_path__id__in"; 42 -> "custom_field_query"
                else -> return null
            }
            add(key, v)
        }
        return out.map { it.key to it.value.joinToString(",") }
    }
}
