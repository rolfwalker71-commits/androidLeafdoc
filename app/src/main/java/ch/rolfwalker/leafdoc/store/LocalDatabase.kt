package ch.rolfwalker.leafdoc.store

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ch.rolfwalker.leafdoc.api.ApiCorrespondent
import ch.rolfwalker.leafdoc.api.ApiCustomField
import ch.rolfwalker.leafdoc.api.ApiDates
import ch.rolfwalker.leafdoc.api.ApiDocument
import ch.rolfwalker.leafdoc.api.ApiDocumentType
import ch.rolfwalker.leafdoc.api.ApiJson
import ch.rolfwalker.leafdoc.api.ApiSavedView
import ch.rolfwalker.leafdoc.api.ApiStoragePath
import ch.rolfwalker.leafdoc.api.ApiTag
import ch.rolfwalker.leafdoc.sync.OutboxItem
import ch.rolfwalker.leafdoc.sync.OutboxPayload
import ch.rolfwalker.leafdoc.sync.OutboxStatus
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.util.UUID

/** Persistence (SQLite). Documents and metadata are stored as JSON rows, the full text in its own table. */
class LocalDatabase(ctx: Context, file: File?) : SQLiteOpenHelper(ctx, file?.absolutePath, null, 1) {

    data class Snapshot(
        val docs: List<Doc> = emptyList(),
        val tags: List<Tag> = emptyList(),
        val correspondents: List<Correspondent> = emptyList(),
        val types: List<DocType> = emptyList(),
        val paths: List<StoragePath> = emptyList(),
        val fields: List<CustomField> = emptyList(),
        val views: List<SavedView> = emptyList(),
    )

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE docs (id INTEGER PRIMARY KEY, json TEXT NOT NULL)")
        db.execSQL("CREATE TABLE content (id INTEGER PRIMARY KEY, text TEXT NOT NULL)")
        db.execSQL("CREATE TABLE meta (kind TEXT PRIMARY KEY, json TEXT NOT NULL)")
        db.execSQL("CREATE TABLE outbox (id TEXT PRIMARY KEY, created INTEGER NOT NULL, payload TEXT NOT NULL, summary TEXT NOT NULL, doc_id INTEGER, status TEXT NOT NULL, error TEXT, snapshot TEXT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    private val db: SQLiteDatabase get() = writableDatabase
    private val docSer = Doc.serializer()

    // ---- reading ----

    private fun <T> meta(kind: String, s: KSerializer<T>): List<T> =
        db.rawQuery("SELECT json FROM meta WHERE kind = ?", arrayOf(kind)).use { c ->
            if (c.moveToFirst()) runCatching { ApiJson.decodeFromString(ListSerializer(s), c.getString(0)) }.getOrDefault(emptyList()) else emptyList()
        }

    fun allDocs(): List<Doc> = db.rawQuery("SELECT json FROM docs", null).use { c ->
        val out = ArrayList<Doc>(c.count)
        while (c.moveToNext()) runCatching { ApiJson.decodeFromString(docSer, c.getString(0)) }.getOrNull()?.let { out += it }
        out
    }

    fun doc(id: Int): Doc? = db.rawQuery("SELECT json FROM docs WHERE id = ?", arrayOf("$id")).use { c ->
        if (c.moveToFirst()) runCatching { ApiJson.decodeFromString(docSer, c.getString(0)) }.getOrNull() else null
    }

    fun snapshot(): Snapshot {
        val byName = compareBy<String, String>(String.CASE_INSENSITIVE_ORDER) { it }
        return Snapshot(
            docs = allDocs(),
            tags = meta("tags", ApiTag.serializer()).map { Tag(it.id, it.name, it.color ?: "#888888", it.isInboxTag ?: false, it.parent, it.documentCount ?: 0) }.sortedWith(compareBy(byName) { it.name }),
            correspondents = meta("correspondents", ApiCorrespondent.serializer()).map { Correspondent(it.id, it.name, it.documentCount ?: 0) }.sortedWith(compareBy(byName) { it.name }),
            types = meta("types", ApiDocumentType.serializer()).map { DocType(it.id, it.name, it.documentCount ?: 0) }.sortedWith(compareBy(byName) { it.name }),
            paths = meta("paths", ApiStoragePath.serializer()).map { StoragePath(it.id, it.name, it.path ?: "") },
            fields = meta("fields", ApiCustomField.serializer()).map { f -> CustomField(f.id, f.name, f.dataType, f.selectOptions.map { FieldOption(it.first, it.second) }) },
            views = meta("views", ApiSavedView.serializer()).map {
                SavedView(it.id, it.name, it.filterRules, it.sortField, it.sortReverse ?: true, it.showInSidebar ?: true, it.showOnDashboard ?: false)
            }.sortedWith(compareBy(byName) { it.name }),
        )
    }

    fun allDocumentIds(): Set<Int> = db.rawQuery("SELECT id FROM docs", null).use { c ->
        val s = HashSet<Int>(c.count); while (c.moveToNext()) s += c.getInt(0); s
    }

    /** Full-text match in the stored content (case-insensitive). */
    fun contentMatches(query: String): Set<Int> {
        if (query.isBlank()) return emptySet()
        val q = "%" + query.lowercase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        return db.rawQuery("SELECT id FROM content WHERE lower(text) LIKE ? ESCAPE '\\'", arrayOf(q)).use { c ->
            val s = HashSet<Int>(); while (c.moveToNext()) s += c.getInt(0); s
        }
    }

    fun content(id: Int): String = db.rawQuery("SELECT text FROM content WHERE id = ?", arrayOf("$id")).use { c -> if (c.moveToFirst()) c.getString(0) else "" }

    // ---- writing ----

    private fun put(d: Doc) {
        db.insertWithOnConflict("docs", null, ContentValues().apply { put("id", d.id); put("json", ApiJson.encodeToString(docSer, d)) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun upsert(api: List<ApiDocument>) {
        if (api.isEmpty()) return
        db.beginTransaction()
        try {
            for (a in api) {
                val old = doc(a.id) ?: Doc(id = a.id, created = System.currentTimeMillis(), added = System.currentTimeMillis(), modified = System.currentTimeMillis())
                val created = ApiDates.parseDay(a.created) ?: ApiDates.parse(a.added) ?: old.created
                val d = old.copy(
                    title = a.title,
                    created = created,
                    added = ApiDates.parse(a.added) ?: created,
                    modified = ApiDates.parse(a.modified) ?: System.currentTimeMillis(),
                    asn = a.archiveSerialNumber,
                    correspondent = a.correspondent,
                    documentType = a.documentType,
                    storagePath = a.storagePath,
                    tags = a.tags,
                    pageCount = a.pageCount ?: old.pageCount,
                    originalFileName = a.originalFileName ?: old.originalFileName,
                    notes = a.notes?.map { DocNote(it.id, it.note, ApiDates.parse(it.created), it.user?.username) } ?: old.notes,
                    customFields = a.customFields?.map { CFValue(it.field, it.value) } ?: old.customFields,
                )
                put(d)
                a.content?.let { text ->
                    db.insertWithOnConflict("content", null, ContentValues().apply { put("id", a.id); put("text", text) }, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** Writes local (not yet synced) changes of a document. Favorite and pin state stay as stored. */
    fun write(d: Doc) {
        val old = doc(d.id) ?: return
        put(old.copy(title = d.title, tags = d.tags, correspondent = d.correspondent, documentType = d.documentType, storagePath = d.storagePath,
            asn = d.asn, created = d.created, pageCount = d.pageCount, notes = d.notes, customFields = d.customFields))
    }

    fun setLocal(id: Int, change: (Doc) -> Doc) { doc(id)?.let { put(change(it)) } }

    fun deleteDocuments(ids: Collection<Int>) {
        if (ids.isEmpty()) return
        db.beginTransaction()
        try {
            for (id in ids) { db.delete("docs", "id = ?", arrayOf("$id")); db.delete("content", "id = ?", arrayOf("$id")) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    private fun <T> setMeta(kind: String, s: KSerializer<T>, list: List<T>) {
        db.insertWithOnConflict("meta", null, ContentValues().apply { put("kind", kind); put("json", ApiJson.encodeToString(ListSerializer(s), list)) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun replaceMetadata(
        tags: List<ApiTag>?, correspondents: List<ApiCorrespondent>?, types: List<ApiDocumentType>?, paths: List<ApiStoragePath>?,
        fields: List<ApiCustomField>?, views: List<ApiSavedView>?,
    ) {
        db.beginTransaction()
        try {
            tags?.let { setMeta("tags", ApiTag.serializer(), it) }
            correspondents?.let { setMeta("correspondents", ApiCorrespondent.serializer(), it) }
            types?.let { setMeta("types", ApiDocumentType.serializer(), it) }
            paths?.let { setMeta("paths", ApiStoragePath.serializer(), it) }
            fields?.let { setMeta("fields", ApiCustomField.serializer(), it) }
            views?.let { setMeta("views", ApiSavedView.serializer(), it) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    // ---- outbox ----

    fun outbox(): List<OutboxItem> = db.rawQuery("SELECT id, created, payload, summary, doc_id, status, error, snapshot FROM outbox ORDER BY created", null).use { c ->
        val out = mutableListOf<OutboxItem>()
        while (c.moveToNext()) {
            val p = runCatching { ApiJson.decodeFromString(OutboxPayload.serializer(), c.getString(2)) }.getOrNull() ?: continue
            out += OutboxItem(
                id = c.getString(0), createdAt = c.getLong(1), payload = p, summary = c.getString(3),
                docId = if (c.isNull(4)) null else c.getInt(4), status = OutboxStatus.of(c.getString(5)),
                errorText = c.getString(6), serverSnapshot = c.getString(7)?.let { runCatching { ApiJson.decodeFromString(ApiDocument.serializer(), it) }.getOrNull() },
            )
        }
        out
    }

    fun enqueue(payload: OutboxPayload, summary: String, docId: Int?) {
        db.insert("outbox", null, ContentValues().apply {
            put("id", UUID.randomUUID().toString()); put("created", System.currentTimeMillis())
            put("payload", ApiJson.encodeToString(OutboxPayload.serializer(), payload)); put("summary", summary)
            if (docId != null) put("doc_id", docId) else putNull("doc_id")
            put("status", OutboxStatus.PENDING.raw)
        })
    }

    fun updateOutbox(item: OutboxItem) {
        db.update("outbox", ContentValues().apply {
            put("payload", ApiJson.encodeToString(OutboxPayload.serializer(), item.payload)); put("summary", item.summary)
            put("status", item.status.raw); put("error", item.errorText)
            put("snapshot", item.serverSnapshot?.let { ApiJson.encodeToString(ApiDocument.serializer(), it) })
        }, "id = ?", arrayOf(item.id))
    }

    fun removeOutbox(id: String) { db.delete("outbox", "id = ?", arrayOf(id)) }
}
