package ch.rolfwalker.leafdoc.store

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Sync
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import ch.rolfwalker.leafdoc.api.ApiJson
import ch.rolfwalker.leafdoc.api.PaperlessApi
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.core.Prefs
import ch.rolfwalker.leafdoc.ui.Hue
import kotlinx.serialization.Serializable

/** Dashboard cards. All are pure statistics of the local stock and work on any Paperless server without setup. */
enum class DashboardWidget(val raw: String) {
    STATS("stats"), INBOX("inbox"), YEARLY("yearly"), TOP_CORRESPONDENTS("topCorrespondents"), RECENT("recent"),
    SAVED_VIEWS("savedViews"), STORAGE("storage"), TOP_TYPES("topTypes"), TOP_TAGS("topTags"), CLEANUP("cleanup");

    val title: String
        get() = when (this) {
            STATS -> L("Überblick"); INBOX -> L("Inbox"); YEARLY -> L("Dokumente pro Jahr"); TOP_CORRESPONDENTS -> L("Häufigste Korrespondenten")
            RECENT -> L("Zuletzt hinzugefügt"); SAVED_VIEWS -> L("Gespeicherte Ansichten"); STORAGE -> L("Speicher & Sync")
            TOP_TYPES -> L("Dokumenttypen"); TOP_TAGS -> L("Häufigste Tags"); CLEANUP -> L("Aufräumen")
        }

    val hue: Hue
        get() = when (this) {
            STATS -> Hue.DASHBOARD; INBOX -> Hue.INBOX; YEARLY, RECENT -> Hue.RECENT; TOP_CORRESPONDENTS -> Hue.CORRESPONDENTS
            SAVED_VIEWS -> Hue.SAVED_VIEWS; STORAGE -> Hue.OFFLINE; TOP_TYPES -> Hue.TYPES; TOP_TAGS -> Hue.TAGS; CLEANUP -> Hue.WARNING
        }

    val icon: ImageVector
        get() = when (this) {
            STATS -> Icons.Filled.Numbers; INBOX -> Icons.Filled.Inbox; YEARLY -> Icons.Filled.BarChart; TOP_CORRESPONDENTS -> Icons.Filled.People
            RECENT -> Icons.Filled.AccessTime; SAVED_VIEWS -> Icons.Filled.FilterList; STORAGE -> Icons.Filled.Sync; TOP_TYPES -> Icons.Filled.Description
            TOP_TAGS -> Icons.Filled.Label; CLEANUP -> Icons.Filled.AutoFixHigh
        }

    companion object { fun of(s: String) = entries.firstOrNull { it.raw == s } }
}

@Serializable
data class DashboardConfig(
    val widgets: List<String> = listOf("stats", "inbox", "yearly", "topCorrespondents", "recent", "storage", "savedViews"),
    /** Saved views shown as a card. null = the first four. */
    val savedViewIds: List<Int>? = null,
)

class DashboardStore(account: String) {
    private val key = "dashboardConfig.$account"
    var config by mutableStateOf(Prefs.string(key)?.let { runCatching { ApiJson.decodeFromString(DashboardConfig.serializer(), it) }.getOrNull() } ?: DashboardConfig())
        private set
    /** Matches of saved views (from the server when online) */
    var viewResults by mutableStateOf<Map<Int, List<Int>>>(emptyMap())
        private set

    val widgets: List<DashboardWidget> get() = config.widgets.mapNotNull { DashboardWidget.of(it) }

    fun update(c: DashboardConfig) { config = c; Prefs.set(key, ApiJson.encodeToString(DashboardConfig.serializer(), c)) }
    fun setWidgets(list: List<DashboardWidget>) = update(config.copy(widgets = list.map { it.raw }))

    fun isEnabled(w: DashboardWidget) = w in widgets
    fun setEnabled(w: DashboardWidget, on: Boolean) {
        if (on && w !in widgets) setWidgets(widgets + w)
        if (!on) setWidgets(widgets - w)
    }

    /** Which saved views are shown as a card */
    fun shownViews(all: List<SavedView>): List<SavedView> =
        config.savedViewIds?.mapNotNull { id -> all.firstOrNull { it.id == id } } ?: all.take(4)

    fun toggleView(id: Int, all: List<SavedView>) {
        val ids = (config.savedViewIds ?: shownViews(all).map { it.id }).toMutableList()
        if (id in ids) ids.remove(id) else ids += id
        update(config.copy(savedViewIds = ids))
    }

    /** Loads the matches of the shown views. Online exactly from the server, otherwise local approximation. */
    suspend fun refreshViews(views: List<SavedView>, api: PaperlessApi, online: Boolean) {
        if (!online) return
        val out = viewResults.toMutableMap()
        for (v in views) runCatching { api.documentIds(v.rules) }.getOrNull()?.let { out[v.id] = it }
        viewResults = out
    }
}
