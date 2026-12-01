package ch.rolfwalker.leafdoc.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.KSerializer
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/** REST client for a real Paperless-ngx server. */
class LiveApi(baseUrl: String, private val token: String?) : PaperlessApi {
    private val base = baseUrl.trimEnd('/')
    /** Header version: 9 is supported by Paperless-ngx 2.x and 3.x. */
    private val apiVersion = 9

    companion object {
        val client: OkHttpClient by lazy {
            OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS).build()
        }
        private val JSON = "application/json".toMediaType()
        private const val DOC_FIELDS = "id,title,content,correspondent,document_type,storage_path,tags,created,modified,added,archive_serial_number,original_file_name,page_count,notes,custom_fields"
    }

    // ---- request building blocks ----

    private fun url(path: String, query: List<Pair<String, String>> = emptyList()): HttpUrl {
        val u = (base + path).toHttpUrlOrNull() ?: throw ApiError.InvalidUrl()
        return u.newBuilder().apply { query.forEach { addQueryParameter(it.first, it.second) } }.build()
    }

    private fun request(path: String, query: List<Pair<String, String>> = emptyList(), method: String = "GET", body: RequestBody? = null, auth: Boolean = true): Request =
        Request.Builder().url(url(path, query))
            .header("Accept", "application/json; version=$apiVersion")
            .apply { if (auth && token != null) header("Authorization", "Token $token") }
            .method(method, body ?: if (method == "POST" || method == "PATCH") ByteArray(0).toRequestBody(null) else null)
            .build()

    private fun json(e: JsonElement): RequestBody = ApiJson.encodeToString(JsonElement.serializer(), e).toRequestBody(JSON)

    private suspend fun send(r: Request): Pair<ByteArray, Response> = withContext(Dispatchers.IO) {
        try {
            val resp = client.newCall(r).execute()
            val bytes = resp.use { it.body.bytes() }
            when (resp.code) {
                in 200..299 -> bytes to resp
                401 -> throw ApiError.Unauthorized()
                404 -> throw ApiError.NotFound()
                else -> throw ApiError.Http(resp.code, String(bytes))
            }
        } catch (e: ApiError) {
            throw e
        } catch (e: UnknownHostException) {
            throw ApiError.Offline()
        } catch (e: ConnectException) {
            throw ApiError.Offline()
        } catch (e: SocketTimeoutException) {
            throw ApiError.Offline()
        } catch (e: SSLException) {
            throw ApiError.Offline()
        } catch (e: IOException) {
            throw ApiError.Other(e.localizedMessage ?: e.toString())
        }
    }

    private fun <T> decode(s: KSerializer<T>, data: ByteArray): T =
        try { ApiJson.decodeFromString(s, String(data)) } catch (e: Exception) { throw ApiError.Decoding(e.message?.take(300) ?: "") }

    private suspend fun <T> get(s: KSerializer<T>, path: String, query: List<Pair<String, String>> = emptyList()): T = decode(s, send(request(path, query)).first)

    private suspend fun <T> fetchAll(s: KSerializer<T>, path: String, query: List<Pair<String, String>> = emptyList(), pageSize: Int = 250): List<T> {
        val out = mutableListOf<T>()
        var page = 1
        while (true) {
            val p = get(ApiPage.serializer(s), path, query + listOf("page_size" to "$pageSize", "page" to "$page"))
            out += p.results
            if (p.next == null || p.results.isEmpty()) break
            page++
        }
        return out
    }

    // ---- login ----

    override suspend fun login(username: String, password: String): String {
        val body = json(JsonObject(mapOf("username" to JsonPrimitive(username), "password" to JsonPrimitive(password))))
        val (d, _) = send(request("/api/token/", method = "POST", body = body, auth = false))
        return ApiJson.parseToJsonElement(String(d)).jsonObject["token"]?.jsonPrimitive?.content ?: throw ApiError.Decoding("token")
    }

    override suspend fun ping(): String {
        val (_, r) = send(request("/api/documents/", listOf("page_size" to "1", "fields" to "id")))
        return r.header("X-Version") ?: "?"
    }

    // ---- metadata ----

    override suspend fun tags() = fetchAll(ApiTag.serializer(), "/api/tags/")
    override suspend fun correspondents() = fetchAll(ApiCorrespondent.serializer(), "/api/correspondents/")
    override suspend fun documentTypes() = fetchAll(ApiDocumentType.serializer(), "/api/document_types/")
    override suspend fun storagePaths() = fetchAll(ApiStoragePath.serializer(), "/api/storage_paths/")
    override suspend fun customFields() = fetchAll(ApiCustomField.serializer(), "/api/custom_fields/")
    override suspend fun savedViews() = fetchAll(ApiSavedView.serializer(), "/api/saved_views/")

    override suspend fun createTag(name: String, color: String?, parent: Int?): ApiTag {
        val m = mutableMapOf<String, JsonElement>("name" to JsonPrimitive(name))
        color?.let { m["color"] = JsonPrimitive(it) }
        parent?.let { m["parent"] = JsonPrimitive(it) }
        return decode(ApiTag.serializer(), send(request("/api/tags/", method = "POST", body = json(JsonObject(m)))).first)
    }

    override suspend fun createCorrespondent(name: String): ApiCorrespondent =
        decode(ApiCorrespondent.serializer(), send(request("/api/correspondents/", method = "POST", body = json(jsonObj("name" to JsonPrimitive(name))))).first)

    override suspend fun createDocumentType(name: String): ApiDocumentType =
        decode(ApiDocumentType.serializer(), send(request("/api/document_types/", method = "POST", body = json(jsonObj("name" to JsonPrimitive(name))))).first)

    override suspend fun deleteMetadata(kind: MetadataKind, id: Int) { send(request("/api/${kind.path}/$id/", method = "DELETE")) }

    // ---- documents ----

    @kotlinx.serialization.Serializable private data class DocId(val id: Int)

    override suspend fun documents(modifiedAfter: Long?, progress: (Int, Int) -> Unit): Pair<List<ApiDocument>, List<Int>> {
        val q = mutableListOf("ordering" to "id", "fields" to DOC_FIELDS)
        modifiedAfter?.let { q += "modified__gt" to ApiDates.iso(it) }
        val out = mutableListOf<ApiDocument>()
        var page = 1
        while (true) {
            val p = get(ApiPage.serializer(ApiDocument.serializer()), "/api/documents/", q + listOf("page_size" to "100", "page" to "$page"))
            out += p.results
            progress(out.size, p.count)
            if (p.next == null || p.results.isEmpty()) break
            page++
        }
        val all = get(ApiPage.serializer(DocId.serializer()), "/api/documents/", listOf("page_size" to "1", "fields" to "id"))
        return out to (all.all ?: emptyList())
    }

    override suspend fun document(id: Int) = get(ApiDocument.serializer(), "/api/documents/$id/")

    override suspend fun patchDocument(id: Int, fields: Map<String, JsonElement>): ApiDocument =
        decode(ApiDocument.serializer(), send(request("/api/documents/$id/", method = "PATCH", body = json(JsonObject(fields)))).first)

    override suspend fun bulkEdit(ids: List<Int>, method: String, parameters: Map<String, JsonElement>) {
        val body = jsonObj("documents" to jsonInts(ids), "method" to JsonPrimitive(method), "parameters" to JsonObject(parameters))
        send(request("/api/documents/bulk_edit/", method = "POST", body = json(body)))
    }

    override suspend fun deleteDocument(id: Int) { send(request("/api/documents/$id/", method = "DELETE")) }

    override suspend fun file(id: Int, original: Boolean): ByteArray =
        send(request("/api/documents/$id/download/", listOf("original" to original.toString()))).first

    override suspend fun thumbnail(id: Int): ByteArray = send(request("/api/documents/$id/thumb/")).first

    override suspend fun upload(file: File, fileName: String, metadata: UploadMetadata): String {
        val b = MultipartBody.Builder().setType(MultipartBody.FORM)
        metadata.title?.let { b.addFormDataPart("title", it) }
        metadata.created?.let { b.addFormDataPart("created", it) }
        metadata.correspondent?.let { b.addFormDataPart("correspondent", "$it") }
        metadata.documentType?.let { b.addFormDataPart("document_type", "$it") }
        metadata.storagePath?.let { b.addFormDataPart("storage_path", "$it") }
        metadata.archiveSerialNumber?.let { b.addFormDataPart("archive_serial_number", "$it") }
        metadata.tags.forEach { b.addFormDataPart("tags", "$it") }
        b.addFormDataPart("document", fileName.replace("\"", "'"), file.asRequestBody("application/octet-stream".toMediaType()))
        val (d, _) = send(request("/api/documents/post_document/", method = "POST", body = b.build()))
        return String(d).trim('"', ' ', '\n')
    }

    override suspend fun suggestions(id: Int) = get(ApiSuggestions.serializer(), "/api/documents/$id/suggestions/")

    override suspend fun nextAsn(): Int = get(Int.serializer(), "/api/documents/next_asn/")

    override suspend fun search(query: String): List<ApiDocument> =
        get(ApiPage.serializer(ApiDocument.serializer()), "/api/documents/", listOf("query" to query, "page_size" to "50",
            "fields" to "id,title,correspondent,document_type,tags,created,modified,added,archive_serial_number,page_count")).results

    override suspend fun documentIds(rules: List<ApiFilterRule>): List<Int>? {
        val items = SavedViewQuery.items(rules) ?: return null
        return get(ApiPage.serializer(DocId.serializer()), "/api/documents/", items + listOf("page_size" to "1", "fields" to "id")).all
    }

    // ---- notes, share links ----

    override suspend fun addNote(id: Int, text: String): List<ApiNote> =
        decode(ListSerializer(ApiNote.serializer()), send(request("/api/documents/$id/notes/", method = "POST", body = json(jsonObj("note" to JsonPrimitive(text))))).first)

    override suspend fun deleteNote(docId: Int, noteId: Int): List<ApiNote> =
        decode(ListSerializer(ApiNote.serializer()), send(request("/api/documents/$docId/notes/", listOf("id" to "$noteId"), method = "DELETE")).first)

    override suspend fun createShareLink(docId: Int, expiration: Long?, archive: Boolean): String {
        val m = mutableMapOf<String, JsonElement>("document" to JsonPrimitive(docId), "file_version" to JsonPrimitive(if (archive) "archive" else "original"))
        expiration?.let { m["expiration"] = JsonPrimitive(ApiDates.iso(it)) }
        val link = decode(ApiShareLink.serializer(), send(request("/api/share_links/", method = "POST", body = json(JsonObject(m)))).first)
        return url("/share/${link.slug}").toString()
    }

    // ---- system ----

    override suspend fun tasks(): List<ApiTask> {
        val (d, _) = send(request("/api/tasks/"))
        return runCatching { ApiJson.decodeFromString(ListSerializer(ApiTask.serializer()), String(d)) }
            .getOrElse { decode(ApiPage.serializer(ApiTask.serializer()), d).results }
    }

    override suspend fun trash() = fetchAll(ApiTrashItem.serializer(), "/api/trash/")

    override suspend fun trashAction(action: String, ids: List<Int>) {
        send(request("/api/trash/", method = "POST", body = json(jsonObj("action" to JsonPrimitive(action), "documents" to jsonInts(ids)))))
    }
}
