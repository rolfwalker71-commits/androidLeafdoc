package ch.rolfwalker.leafdoc.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.store.DocFilter
import ch.rolfwalker.leafdoc.store.LibraryStore
import ch.rolfwalker.leafdoc.store.Tag
import ch.rolfwalker.leafdoc.ui.ListRow
import ch.rolfwalker.leafdoc.ui.LocalSession
import ch.rolfwalker.leafdoc.ui.RowDivider
import ch.rolfwalker.leafdoc.ui.SearchField
import ch.rolfwalker.leafdoc.ui.Section
import ch.rolfwalker.leafdoc.ui.Sheet
import ch.rolfwalker.leafdoc.ui.ToggleRow
import ch.rolfwalker.leafdoc.ui.Tok
import ch.rolfwalker.leafdoc.ui.ValueRow

/** Multiple selection of tags (indented for nested tags). [live]: every change is reported right away. */
@Composable
fun TagPickerSheet(title: String, initial: Set<Int>, live: Boolean = false, onDismiss: () -> Unit, onChange: (Set<Int>) -> Unit) {
    val library = LocalSession.current.library
    var selection by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    val rows = remember(library.revision, query) {
        val out = mutableListOf<Pair<Tag, Int>>()
        fun walk(t: Tag, d: Int) { out += t to d; library.children(t.id).forEach { walk(it, d + 1) } }
        library.tags.filter { it.parent == null }.forEach { walk(it, 0) }
        val q = query.trim()
        if (q.isEmpty()) out else out.filter { it.first.name.contains(q, ignoreCase = true) }
    }
    Sheet(title, onDismiss, cancel = if (live) null else L("Abbrechen"), done = L("Fertig"), onDone = { if (!live) onChange(selection); onDismiss() }) {
        SearchField(query, { query = it }, L("Suchen"))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(top = 4.dp)) {
            items(rows, key = { it.first.id }) { (t, depth) ->
                Box(Modifier.padding(horizontal = 16.dp).background(Tok.card)) {
                    ListRow(
                        t.name,
                        modifier = Modifier.padding(start = (depth * 20).dp),
                        leading = { Box(Modifier.size(12.dp).clip(CircleShape).background(t.color)) },
                        trailing = { if (t.id in selection) Icon(Icons.Filled.Check, null, tint = Tok.accent) },
                    ) {
                        selection = if (t.id in selection) selection - t.id else selection + t.id
                        if (live) onChange(selection)
                    }
                }
            }
        }
    }
}

/** Single selection (correspondent, type, storage path). */
@Composable
fun ChoiceSheet(
    title: String,
    items: List<LibraryStore.ChoiceItem>,
    selected: Int?,
    noneLabel: String? = L("Keine Auswahl"),
    onDismiss: () -> Unit,
    onPick: (Int?) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = query.trim().let { q -> if (q.isEmpty()) items else items.filter { it.title.contains(q, ignoreCase = true) } }
    Sheet(title, onDismiss, cancel = L("Abbrechen")) {
        SearchField(query, { query = it }, L("Suchen"))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(top = 4.dp)) {
            if (noneLabel != null && query.isEmpty()) item {
                Box(Modifier.padding(horizontal = 16.dp).background(Tok.card)) {
                    ListRow(noneLabel, titleColor = Tok.secondary, trailing = { if (selected == null) Icon(Icons.Filled.Check, null, tint = Tok.accent) }) { onPick(null); onDismiss() }
                }
            }
            items(filtered, key = { it.id }) { item ->
                Column(Modifier.padding(horizontal = 16.dp).background(Tok.card)) {
                    RowDivider()
                    ListRow(
                        item.title, item.subtitle,
                        leading = item.color?.let { c -> { Box(Modifier.size(12.dp).clip(CircleShape).background(c)) } },
                        trailing = { if (selected == item.id) Icon(Icons.Filled.Check, null, tint = Tok.accent) },
                    ) { onPick(item.id); onDismiss() }
                }
            }
        }
    }
}

/** Filter for the document list */
@Composable
fun FilterSheet(filter: DocFilter, onDismiss: () -> Unit, onChange: (DocFilter) -> Unit) {
    val library = LocalSession.current.library
    var sheet by remember { mutableStateOf<String?>(null) }
    Sheet(L("Filter"), onDismiss, done = L("Fertig")) {
        Section(L("Zuordnung")) {
            ValueRow(L("Tags"), if (filter.tagsAll.isEmpty()) L("Alle") else filter.tagsAll.mapNotNull { library.tag(it)?.name }.joinToString(", ")) { sheet = "tags" }
            RowDivider()
            ValueRow(L("Korrespondent"), library.correspondent(filter.correspondent)?.name ?: L("Alle")) { sheet = "corr" }
            RowDivider()
            ValueRow(L("Dokumenttyp"), library.type(filter.documentType)?.name ?: L("Alle")) { sheet = "type" }
        }
        Section(L("Status")) {
            ToggleRow(L("Nur Inbox"), filter.inboxOnly) { onChange(filter.copy(inboxOnly = it)) }
            RowDivider()
            ToggleRow(L("Nur Favoriten"), filter.favoritesOnly) { onChange(filter.copy(favoritesOnly = it)) }
            RowDivider()
            ToggleRow(L("Nur offline verfügbar"), filter.offlineOnly) { onChange(filter.copy(offlineOnly = it)) }
        }
        if (filter.isActive) Section { ListRow(L("Filter zurücksetzen"), titleColor = Tok.red) { onChange(DocFilter()) } }
        androidx.compose.foundation.layout.Spacer(Modifier.size(24.dp))
    }
    when (sheet) {
        "tags" -> TagPickerSheet(L("Tags"), filter.tagsAll, live = true, onDismiss = { sheet = null }) { onChange(filter.copy(tagsAll = it)) }
        "corr" -> ChoiceSheet(L("Korrespondent"), library.correspondentItems, filter.correspondent, L("Alle"), { sheet = null }) { onChange(filter.copy(correspondent = it)) }
        "type" -> ChoiceSheet(L("Dokumenttyp"), library.typeItems, filter.documentType, L("Alle"), { sheet = null }) { onChange(filter.copy(documentType = it)) }
    }
}
