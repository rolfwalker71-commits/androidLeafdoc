package ch.rolfwalker.leafdoc.store

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import ch.rolfwalker.leafdoc.api.ApiFilterRule
import ch.rolfwalker.leafdoc.api.ApiJson
import ch.rolfwalker.leafdoc.api.boolValue
import ch.rolfwalker.leafdoc.api.isNull
import ch.rolfwalker.leafdoc.api.numberValue
import ch.rolfwalker.leafdoc.api.stringValue
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.core.localDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.time.LocalDate
import java.time.ZoneId

/** Central read state of the interface. Reloaded from the database after every sync and every local change. */
class LibraryStore {
    var docs by mutableStateOf<List<Doc>>(emptyList()); private set
    var tags by mutableStateOf<List<Tag>>(emptyList()); private set
    var correspondents by mutableStateOf<List<Correspondent>>(emptyList()); private set
    var types by mutableStateOf<List<DocType>>(emptyList()); private set
    var paths by mutableStateOf<List<StoragePath>>(emptyList()); private set
    var fields by mutableStateOf<List<CustomField>>(emptyList()); private set
    var views by mutableStateOf<List<SavedView>>(emptyList()); private set
    var revision by mutableIntStateOf(0); private set

    private var docById: Map<Int, Doc> = emptyMap()
    private var tagById: Map<Int, Tag> = emptyMap()
    private var corrById: Map<Int, Correspondent> = emptyMap()
    private var typeById: Map<Int, DocType> = emptyMap()
    private var pathById: Map<Int, StoragePath> = emptyMap()
    private var fieldById: Map<Int, CustomField> = emptyMap()

    fun load(s: LocalDatabase.Snapshot) {
        docById = s.docs.associateBy { it.id }; tagById = s.tags.associateBy { it.id }; corrById = s.correspondents.associateBy { it.id }
        typeById = s.types.associateBy { it.id }; pathById = s.paths.associateBy { it.id }; fieldById = s.fields.associateBy { it.id }
        docs = s.docs; tags = s.tags; correspondents = s.correspondents; types = s.types; paths = s.paths; fields = s.fields; views = s.views
        revision++
    }

    /** Replaces single documents right away (local edits), without reloading everything. */
    fun update(changed: List<Doc>) {
        if (changed.isEmpty()) return
        val m = docById.toMutableMap()
        changed.forEach { m[it.id] = it }
        docById = m
        docs = docs.map { m[it.id] ?: it }
        revision++
    }

    fun remove(ids: Collection<Int>) {
        if (ids.isEmpty()) return
        docById = docById - ids.toSet()
        docs = docs.filter { it.id !in ids }
        revision++
    }

    fun doc(id: Int): Doc? { revision; return docById[id] }
    fun tag(id: Int): Tag? = tagById[id]
    fun correspondent(id: Int?): Correspondent? = id?.let { corrById[it] }
    fun type(id: Int?): DocType? = id?.let { typeById[it] }
    fun path(id: Int?): StoragePath? = id?.let { pathById[it] }
    fun field(id: Int): CustomField? = fieldById[id]

    val inboxTagIds: Set<Int> get() = tags.filter { it.isInbox }.map { it.id }.toSet()
    val inboxDocs: List<Doc> get() { val inbox = inboxTagIds; return docs.filter { d -> d.tags.any { it in inbox } }.sortedByDescending { it.added } }
    val inboxCount: Int get() = inboxDocs.size
    val rootTags: List<Tag> get() = tags.filter { it.parent == null && !it.isInbox }
    fun children(id: Int): List<Tag> = tags.filter { it.parent == id }

    /** The tag and all sub-tags (nested tags) */
    fun tagTree(id: Int): Set<Int> {
        val out = mutableSetOf(id); val queue = ArrayDeque(listOf(id))
        while (queue.isNotEmpty()) { val n = queue.removeLast(); for (c in children(n)) if (out.add(c.id)) queue += c.id }
        return out
    }

    // ---- money field ----

    /** First monetary field of the server. Shown as amount next to the document in lists. */
    val moneyFieldId: Int? get() = fields.firstOrNull { it.dataType == "monetary" }?.id
    fun money(d: Doc): Money? = moneyFieldId?.let { Money.parse(d.fieldValue(it)) }

    // ---- filtering and sorting ----

    fun documents(f: DocFilter, sort: SortOption = SortOption.CREATED, contentMatches: Set<Int> = emptySet()): List<Doc> {
        val q = f.query.trim().lowercase()
        val inbox = inboxTagIds
        val list = docs.filter { d ->
            if (f.tagsAll.isNotEmpty() && !d.tags.containsAll(f.tagsAll)) return@filter false
            if (f.tagsNone.isNotEmpty() && d.tags.any { it in f.tagsNone }) return@filter false
            if (f.correspondent != null && d.correspondent != f.correspondent) return@filter false
            if (f.documentType != null && d.documentType != f.documentType) return@filter false
            if (f.inboxOnly && d.tags.none { it in inbox }) return@filter false
            if (f.favoritesOnly && !d.isFavorite) return@filter false
            if (f.offlineOnly && d.offline != OfflineState.PINNED) return@filter false
            if (f.ids != null) { if (d.id !in f.ids) return@filter false } else if (!matchesAll(f.rules, d)) return@filter false
            if (q.isNotEmpty()) {
                val hay = (d.title + " " + (correspondent(d.correspondent)?.name ?: "") + " " + (d.asn?.toString() ?: "")).lowercase()
                if (!hay.contains(q) && d.id !in contentMatches) return@filter false
            }
            true
        }
        return when (sort) {
            SortOption.CREATED -> list.sortedWith(compareByDescending<Doc> { it.created }.thenByDescending { it.id })
            SortOption.ADDED -> list.sortedByDescending { it.added }
            SortOption.TITLE -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            SortOption.AMOUNT -> list.sortedByDescending { money(it)?.amount ?: Double.NEGATIVE_INFINITY }
        }
    }

    // ---- evaluate saved views locally ----

    /** Rule types where several rules mean "or" (Paperless frontend: *_ANY) */
    private val anyTypes = setOf(22, 26, 27, 28)

    /** Evaluates saved server filter rules locally (offline approximation). Rules that can't be evaluated don't filter. */
    fun matchesAll(rules: List<ApiFilterRule>, d: Doc): Boolean {
        for ((type, list) in rules.groupBy { it.ruleType }) {
            if (type in anyTypes) {
                val results = list.mapNotNull { match(it, d) }
                if (results.isNotEmpty() && true !in results) return false
            } else {
                for (r in list) if (match(r, d) == false) return false
            }
        }
        return true
    }

    /** Does a view contain rules that can't be (fully) evaluated locally? */
    fun isPartiallySupported(rules: List<ApiFilterRule>): Boolean {
        val probe = docs.firstOrNull() ?: return false
        return rules.any { match(it, probe) == null }
    }

    /** true/false = match, null = rule type can't be evaluated locally */
    private fun match(r: ApiFilterRule, d: Doc): Boolean? {
        val v = r.value ?: ""
        val inbox = inboxTagIds
        return when (r.ruleType) {
            0, 19 -> d.title.contains(v, ignoreCase = true)
            2 -> v.toIntOrNull()?.let { d.asn == it }
            3, 26 -> v.toIntOrNull()?.let { d.correspondent == it }
            4, 27 -> v.toIntOrNull()?.let { d.documentType == it }
            25, 28 -> v.toIntOrNull()?.let { d.storagePath == it }
            5 -> if (v == "false") d.tags.none { it in inbox } else d.tags.any { it in inbox }
            6, 22 -> v.toIntOrNull()?.let { it in d.tags }
            7 -> if (v == "false") d.tags.isEmpty() else d.tags.isNotEmpty()
            17 -> v.toIntOrNull()?.let { it !in d.tags }
            18 -> if (v == "false") d.asn != null else d.asn == null
            20 -> relativeDateRule(v, d)
            42 -> customFieldQuery(v, d)
            else -> null
        }
    }

    private val relativeRegex = Regex("""(added|created|modified):\[-(\d+) (day|week|month|year)s? to now]""")

    /** Only supports full-text expressions of the form `added:[-1 month to now]`. */
    private fun relativeDateRule(s: String, d: Doc): Boolean? {
        val m = relativeRegex.matchEntire(s) ?: return null
        val n = m.groupValues[2].toLongOrNull() ?: 1
        val now = LocalDate.now()
        val from = when (m.groupValues[3]) { "day" -> now.minusDays(n); "week" -> now.minusWeeks(n); "month" -> now.minusMonths(n); else -> now.minusYears(n) }
        val fromMs = from.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val date = when (m.groupValues[1]) { "added" -> d.added; "created" -> d.created; else -> d.modified }
        return date >= fromMs
    }

    /** Evaluates `custom_field_query` (type 42), e.g. `["OR",[[1,"exact","true"]]]`. */
    private fun customFieldQuery(s: String, d: Doc): Boolean? {
        val json = runCatching { ApiJson.parseToJsonElement(s) as? JsonArray }.getOrNull() ?: return null
        fun eval(node: JsonArray): Boolean? {
            if (node.size == 3) {
                val f0 = node[0] as? JsonPrimitive
                val field = f0?.intOrNull ?: f0?.content?.let { name -> fields.firstOrNull { it.name == name }?.id }
                val op = (node[1] as? JsonPrimitive)?.content
                if (field != null && op != null) return compare(field, op, node[2], d)
            }
            if (node.size != 2) return null
            val op = (node[0] as? JsonPrimitive)?.content ?: return null
            val children = (node[1] as? JsonArray)?.map { (it as? JsonArray) ?: return null } ?: return null
            val results = children.map { eval(it) }
            if (results.any { it == null }) return null
            return when (op.uppercase()) { "AND" -> results.all { it == true }; "OR" -> results.any { it == true }; else -> null }
        }
        return eval(json)
    }

    private fun compare(field: Int, op: String, value: JsonElement, d: Doc): Boolean? {
        val cur = d.fieldValue(field)
        val curNull = cur.isNull
        val target = (value as? JsonPrimitive)?.content?.lowercase() ?: value.toString().lowercase()
        return when (op) {
            "exact" -> if (curNull) false else if (target == "true" || target == "false") cur.boolValue == (target == "true") else cur.stringValue?.lowercase() == target
            "isnull" -> if (target == "true" || target == "1") curNull else !curNull
            "exists" -> if (target == "true" || target == "1") !curNull else curNull
            "icontains", "contains" -> cur.stringValue?.lowercase()?.contains(target) ?: false
            "gt", "gte", "lt", "lte" -> {
                val a = cur.numberValue ?: return null; val b = target.toDoubleOrNull() ?: return null
                when (op) { "gt" -> a > b; "gte" -> a >= b; "lt" -> a < b; else -> a <= b }
            }
            "in" -> (value as? JsonArray)?.map { (it as? JsonPrimitive)?.content?.lowercase() }?.contains(cur.stringValue?.lowercase() ?: "")
            else -> null
        }
    }

    fun apply(view: SavedView): List<Doc> {
        val sort = when (view.sortField) { "title" -> SortOption.TITLE; "added" -> SortOption.ADDED; else -> SortOption.CREATED }
        return documents(DocFilter(rules = view.rules), sort)
    }

    // ---- dashboard statistics (pure functions on the local stock, offline) ----

    val totalPages: Int get() = docs.sumOf { it.pageCount }

    fun addedSince(days: Int): Int {
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        return docs.count { it.added >= cutoff }
    }

    data class NamedCount(val id: String, val name: String, val count: Int, val refId: Int?)

    fun documentsPerYear(): List<NamedCount> {
        val thisYear = LocalDate.now().year
        return docs.groupingBy { it.created.localDate.year }.eachCount().filterKeys { it <= thisYear }.toSortedMap().entries.toList()
            .takeLast(10).map { NamedCount("${it.key}", "${it.key}", it.value, null) }
    }

    fun topCorrespondents(n: Int = 6) = docs.mapNotNull { it.correspondent }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(n)
        .mapNotNull { e -> correspondent(e.key)?.let { NamedCount("c${e.key}", it.name, e.value, e.key) } }

    fun topTypes(n: Int = 6) = docs.mapNotNull { it.documentType }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(n)
        .mapNotNull { e -> type(e.key)?.let { NamedCount("t${e.key}", it.name, e.value, e.key) } }

    fun topTags(n: Int = 8): List<NamedCount> {
        val inbox = inboxTagIds
        return docs.flatMap { it.tags }.filter { it !in inbox }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(n)
            .mapNotNull { e -> tag(e.key)?.let { NamedCount("g${e.key}", it.name, e.value, e.key) } }
    }

    val withoutCorrespondent: List<Doc> get() = docs.filter { it.correspondent == null }
    val withoutType: List<Doc> get() = docs.filter { it.documentType == null }
    val withoutTags: List<Doc> get() = docs.filter { it.tags.isEmpty() }
    val futureDated: List<Doc> get() = docs.filter { it.created > System.currentTimeMillis() + 86_400_000L }

    // ---- choice items ----

    data class ChoiceItem(val id: Int, val title: String, val subtitle: String? = null, val color: Color? = null)

    val correspondentItems get() = correspondents.map { ChoiceItem(it.id, it.name, L("%d Dokumente", it.documentCount)) }
    val typeItems get() = types.map { ChoiceItem(it.id, it.name, L("%d Dokumente", it.documentCount)) }
    val pathItems get() = paths.map { ChoiceItem(it.id, it.name, it.path) }

    fun tagNames(ids: List<Int>): String = ids.mapNotNull { tag(it)?.name }.joinToString(", ")
}
