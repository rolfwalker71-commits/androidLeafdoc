package ch.rolfwalker.leafdoc.store

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.TextFields
import ch.rolfwalker.leafdoc.api.ApiFilterRule
import ch.rolfwalker.leafdoc.api.numberValue
import ch.rolfwalker.leafdoc.core.L
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

// UI value types. The interface only works with these, never with the database rows directly.

enum class OfflineState { REMOTE, CACHED, PINNED }

@Serializable
data class DocNote(val id: Int, val text: String, val created: Long? = null, val user: String? = null)

@Serializable
data class CFValue(val field: Int, val value: JsonElement? = null)

/** Stored form of a document (one row per document, JSON). Dates are epoch ms. */
@Serializable
data class Doc(
    val id: Int,
    val title: String = "",
    val created: Long = 0,
    val added: Long = 0,
    val modified: Long = 0,
    val asn: Int? = null,
    val correspondent: Int? = null,
    val documentType: Int? = null,
    val storagePath: Int? = null,
    val tags: List<Int> = emptyList(),
    val pageCount: Int = 1,
    val originalFileName: String = "",
    val notes: List<DocNote> = emptyList(),
    val customFields: List<CFValue> = emptyList(),
    val isFavorite: Boolean = false,
    val pinned: Boolean = false,
    @kotlinx.serialization.Transient val offline: OfflineState = OfflineState.REMOTE,
    @kotlinx.serialization.Transient val hasPendingChanges: Boolean = false,
) {
    fun fieldValue(id: Int): JsonElement? = customFields.firstOrNull { it.field == id }?.value
}

data class Tag(val id: Int, val name: String, val colorHex: String, val isInbox: Boolean, val parent: Int?, val documentCount: Int) {
    val color: Color get() = colorOfHex(colorHex) ?: Color.Gray
}

data class Correspondent(val id: Int, val name: String, val documentCount: Int)
data class DocType(val id: Int, val name: String, val documentCount: Int)
data class StoragePath(val id: Int, val name: String, val path: String)

@Serializable
data class FieldOption(val id: String, val label: String)

data class CustomField(val id: Int, val name: String, val dataType: String, val options: List<FieldOption>) {
    val icon: ImageVector
        get() = when (dataType) {
            "monetary" -> Icons.Filled.AttachMoney
            "date" -> Icons.Filled.CalendarToday
            "boolean" -> Icons.Filled.CheckCircleOutline
            "integer", "float" -> Icons.Filled.Numbers
            "url" -> Icons.Filled.Link
            "select" -> Icons.Filled.List
            "documentlink" -> Icons.Filled.Description
            else -> Icons.Filled.TextFields
        }
}

data class SavedView(
    val id: Int, val name: String, val rules: List<ApiFilterRule>, val sortField: String?, val sortReverse: Boolean,
    val showInSidebar: Boolean, val showOnDashboard: Boolean,
)

fun colorOfHex(hex: String): Color? {
    val s = hex.trim().removePrefix("#")
    if (s.length != 6) return null
    val v = s.toLongOrNull(16) ?: return null
    return Color(0xFF000000 or v)
}

enum class SortOption(val raw: String) {
    CREATED("created"), ADDED("added"), TITLE("title"), AMOUNT("amount");
    val title: String get() = when (this) { CREATED -> L("Erstellt"); ADDED -> L("Hinzugefügt"); TITLE -> L("Titel A–Z"); AMOUNT -> L("Betrag") }
    companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } ?: ADDED }
}

data class DocFilter(
    val tagsAll: Set<Int> = emptySet(),
    val tagsNone: Set<Int> = emptySet(),
    val correspondent: Int? = null,
    val documentType: Int? = null,
    val inboxOnly: Boolean = false,
    val favoritesOnly: Boolean = false,
    val offlineOnly: Boolean = false,
    val query: String = "",
    val rules: List<ApiFilterRule> = emptyList(),
    /** Result of a saved view evaluated on the server (wins over `rules`) */
    val ids: Set<Int>? = null,
) {
    val isActive: Boolean get() = this != DocFilter()
}

/** Amount from a Paperless monetary field: text with currency code, e.g. «CHF89.90» or «EUR12.30». */
data class Money(val amount: Double, val currency: String?) {
    companion object {
        fun parse(v: JsonElement?): Money? {
            if (v == null || v is JsonNull) return null
            val p = v as? JsonPrimitive ?: return null
            if (!p.isString) return p.numberValue?.let { Money(it, null) }
            val t = p.content.trim()
            if (t.isEmpty()) return null
            val code = t.takeWhile { it.isLetter() }.uppercase()
            val digits = t.drop(code.length).filter { it.isDigit() || it == '.' || it == '-' }
            val a = digits.toDoubleOrNull() ?: return null
            return Money(a, if (code.length == 3) code else null)
        }
    }
}
