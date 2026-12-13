package ch.rolfwalker.leafdoc.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import ch.rolfwalker.leafdoc.core.tr
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.leafdoc.core.AppFormat
import ch.rolfwalker.leafdoc.core.Fmt
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.core.Prefs
import ch.rolfwalker.leafdoc.store.Doc
import ch.rolfwalker.leafdoc.store.DocFilter
import ch.rolfwalker.leafdoc.store.OfflineState
import ch.rolfwalker.leafdoc.store.SortOption
import ch.rolfwalker.leafdoc.sync.bulkCorrespondent
import ch.rolfwalker.leafdoc.sync.bulkDelete
import ch.rolfwalker.leafdoc.sync.bulkMerge
import ch.rolfwalker.leafdoc.sync.bulkPin
import ch.rolfwalker.leafdoc.sync.bulkTags
import ch.rolfwalker.leafdoc.sync.bulkType
import ch.rolfwalker.leafdoc.sync.deleteDocument
import ch.rolfwalker.leafdoc.sync.toggleFavorite
import ch.rolfwalker.leafdoc.ui.DocThumbnail
import ch.rolfwalker.leafdoc.ui.EmptyState
import ch.rolfwalker.leafdoc.ui.LibrarySource
import ch.rolfwalker.leafdoc.ui.LocalNav
import ch.rolfwalker.leafdoc.ui.LocalSession
import ch.rolfwalker.leafdoc.ui.OfflineBadge
import ch.rolfwalker.leafdoc.ui.Route
import ch.rolfwalker.leafdoc.ui.Screen
import ch.rolfwalker.leafdoc.ui.SearchField
import ch.rolfwalker.leafdoc.ui.Sheet
import ch.rolfwalker.leafdoc.ui.SyncBanner
import ch.rolfwalker.leafdoc.ui.TagChips
import ch.rolfwalker.leafdoc.ui.Tok
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Row in the list view: fixed thumbnail width, at most two title lines, one meta line, one line of tags. */
@Composable
fun DocumentRow(doc: Doc) {
    val library = LocalSession.current.library
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DocThumbnail(doc.id, Modifier.width(48.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(doc.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(library.correspondent(doc.correspondent)?.name, library.type(doc.documentType)?.name).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, fontSize = 13.sp, color = Tok.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (doc.tags.isNotEmpty()) TagChips(doc.tags, max = 2)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(AppFormat.shortDay(doc.created), fontSize = 12.sp, color = Tok.secondary)
            library.money(doc)?.let { Text(Fmt.money(it.amount, it.currency), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (doc.hasPendingChanges) Icon(Icons.Filled.Autorenew, null, tint = Tok.orange, modifier = Modifier.size(14.dp))
                if (doc.isFavorite) Icon(Icons.Filled.Star, null, tint = Tok.yellow, modifier = Modifier.size(14.dp))
                OfflineBadge(doc.offline)
            }
        }
    }
}

/** Tile in the grid view. All tiles have the same structure and height. */
@Composable
fun DocumentCard(doc: Doc) {
    val library = LocalSession.current.library
    Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Tok.card).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            DocThumbnail(doc.id, Modifier.fillMaxWidth())
            Row(Modifier.align(Alignment.TopEnd).padding(6.dp).clip(CircleShape).background(Tok.card.copy(alpha = 0.85f)).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (doc.isFavorite) Icon(Icons.Filled.Star, null, tint = Tok.yellow, modifier = Modifier.size(14.dp))
                OfflineBadge(doc.offline)
            }
        }
        Text(doc.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(library.correspondent(doc.correspondent)?.name, AppFormat.shortDay(doc.created)).joinToString(" · "),
            fontSize = 11.sp, color = Tok.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private enum class BulkPicker { TAGS, CORRESPONDENT, TYPE }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DocumentListScreen(source: LibrarySource, selected: Int? = null, onSelect: ((Int) -> Unit)? = null, onSource: ((LibrarySource) -> Unit)? = null) {
    val session = LocalSession.current
    val library = session.library
    val sync = session.sync
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    val sort = SortOption.of(Prefs.string("documentListSort"))
    var grid by remember { mutableStateOf(false) }
    var extra by remember { mutableStateOf(DocFilter()) }
    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<Int>()) }
    var contentMatches by remember { mutableStateOf(setOf<Int>()) }
    var showFilter by remember { mutableStateOf(false) }
    var showSync by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<BulkPicker?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var viewIds by remember { mutableStateOf<Set<Int>?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 3) { contentMatches = emptySet(); return@LaunchedEffect }
        delay(250)
        contentMatches = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { sync.db.contentMatches(q) }
    }

    // Saved views are evaluated on the server when online (exact), approximated locally offline.
    suspend fun loadViewIds() {
        val v = (source as? LibrarySource.View)?.let { s -> library.views.firstOrNull { it.id == s.id } }
        viewIds = if (v != null && sync.network.isOnline) runCatching { sync.api.documentIds(v.rules) }.getOrNull()?.toSet() else null
    }
    LaunchedEffect(source, sync.network.isOnline, sync.lastSync) { loadViewIds() }

    val list = remember(library.revision, source, query, sort, extra, contentMatches, viewIds) {
        val base = source.baseFilter(library)
        var f = base.copy(
            tagsAll = base.tagsAll + extra.tagsAll,
            correspondent = extra.correspondent ?: base.correspondent,
            documentType = extra.documentType ?: base.documentType,
            inboxOnly = base.inboxOnly || extra.inboxOnly,
            favoritesOnly = base.favoritesOnly || extra.favoritesOnly,
            offlineOnly = base.offlineOnly || extra.offlineOnly,
            query = query,
        )
        if (source is LibrarySource.View && viewIds != null) f = f.copy(ids = viewIds)
        var l = library.documents(f, sort, contentMatches)
        if (source == LibrarySource.Recent) { val cutoff = System.currentTimeMillis() - 30 * 86_400_000L; l = l.filter { it.added >= cutoff } }
        l
    }
    val partialNote = (source as? LibrarySource.View)?.let { s -> library.views.firstOrNull { it.id == s.id } }
        ?.takeIf { viewIds == null && library.isPartiallySupported(it.rules) }
        ?.let { L("Offline nur teilweise ausgewertet: Diese Ansicht nutzt Filter, die nur der Server vollständig kennt.") }

    fun open(d: Doc) {
        when {
            selecting -> picked = if (d.id in picked) picked - d.id else picked + d.id
            onSelect != null -> onSelect(d.id)
            else -> nav.push(Route.Doc(d.id))
        }
    }

    // The main list has its own search bar and filter chips; on tablets the chips also switch to saved views.
    val home = source == LibrarySource.All
    Screen(
        title = source.title(library),
        showScan = !selecting,
        leading = if (selecting) ({ TextButton(onClick = { picked = list.map { it.id }.toSet() }) { Text(L("Alle")) } }) else null,
        actions = {
            if (!selecting && !home) IconButton(onClick = { showSearch = !showSearch; if (!showSearch) query = "" }) { Icon(Icons.Filled.Search, L("Suche")) }
            Box {
                IconButton(onClick = { showMenu = true }) { Icon(if (extra.isActive) Icons.Filled.FilterAlt else Icons.Filled.MoreVert, null) }
                DropdownMenu(showMenu, { showMenu = false }) {
                    Text(L("Sortierung"), style = MaterialTheme.typography.labelMedium, color = Tok.secondary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    SortOption.entries.forEach { o ->
                        DropdownMenuItem(text = { Text(o.title) }, onClick = { Prefs.set("documentListSort", o.raw); showMenu = false },
                            trailingIcon = { if (o == sort) Icon(Icons.Filled.CheckCircle, null, tint = Tok.accent) })
                    }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text(if (grid) L("Als Liste") else L("Als Raster")) }, leadingIcon = { Icon(if (grid) Icons.Filled.ViewList else Icons.Filled.GridView, null) },
                        onClick = { grid = !grid; showMenu = false })
                    DropdownMenuItem(text = { Text(L("Filter")) }, leadingIcon = { Icon(Icons.Filled.FilterList, null) }, onClick = { showFilter = true; showMenu = false })
                }
            }
            TextButton(onClick = { selecting = !selecting; picked = emptySet() }) { Text(if (selecting) L("Fertig") else L("Auswählen")) }
        },
        bottomBar = {
            if (selecting) BottomAppBar {
                val on = picked.isNotEmpty()
                IconButton(onClick = { picker = BulkPicker.TAGS }, enabled = on) { Icon(Icons.Filled.Label, L("Tags")) }
                IconButton(onClick = { picker = BulkPicker.CORRESPONDENT }, enabled = on) { Icon(Icons.Filled.Person, L("Korrespondent")) }
                IconButton(onClick = { picker = BulkPicker.TYPE }, enabled = on) { Icon(Icons.Filled.Description, L("Typ")) }
                IconButton(onClick = { sync.bulkPin(picked.toList(), true); selecting = false; picked = emptySet() }, enabled = on) { Icon(Icons.Filled.DownloadForOffline, L("Offline")) }
                IconButton(onClick = { sync.bulkMerge(picked.toList()); selecting = false; picked = emptySet() }, enabled = picked.size >= 2) { Icon(Icons.Filled.CallMerge, L("Zusammenführen")) }
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                IconButton(onClick = { confirmDelete = true }, enabled = on) { Icon(Icons.Filled.Delete, L("Löschen"), tint = if (on) Tok.red else Tok.tertiary) }
            }
        },
    ) { pad ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { refreshing = true; sync.sync(manual = true); loadViewIds(); refreshing = false } },
            modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
        ) {
            Column(Modifier.fillMaxSize()) {
                if (home && onSelect == null) SearchPill(session.account.username, { nav.push(Route.Search) }, { nav.push(Route.Account) })
                else if (home || showSearch || query.isNotEmpty()) SearchField(query, { query = it }, L("Titel, Inhalt, Korrespondent"))
                if (home || onSource != null) FilterChips(extra, { extra = it }) { s -> if (onSource != null) onSource(s) else nav.push(Route.Source(s)) }
                if (list.isEmpty()) {
                    EmptyState(
                        if (query.isEmpty()) Icons.Filled.Description else Icons.Filled.Search,
                        if (query.isEmpty()) L("Keine Dokumente") else L("Keine Treffer"),
                        if (query.isEmpty()) L("Für diese Auswahl gibt es nichts.") else L("Für «%s» wurde nichts gefunden.", query),
                        Modifier.padding(top = 60.dp),
                    )
                } else if (grid) {
                    LazyVerticalGrid(GridCells.Adaptive(140.dp), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, pad.calculateBottomPadding() + 96.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(list, key = { it.id }) { d -> Cell(d, selecting, d.id in picked, false, { open(d) }) { DocumentCard(d) } }
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = pad.calculateBottomPadding() + 96.dp)) {
                        if (onSelect == null) item { SyncBanner(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { showSync = true } }
                        partialNote?.let { n ->
                            item { Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Warning, null, tint = Tok.orange, modifier = Modifier.size(16.dp)); Text(n, fontSize = 12.sp, color = Tok.orange)
                            } }
                        }
                        val groups: List<Pair<String?, List<Doc>>> =
                            if (sort == SortOption.CREATED) list.groupBy { AppFormat.monthTitle(it.created) }.map { it.key to it.value } else listOf(null to list)
                        for ((month, items) in groups) {
                            if (month != null) item(key = "h$month") {
                                Text(month, style = MaterialTheme.typography.titleSmall, color = Tok.accent, modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 8.dp))
                            }
                            items(items, key = { it.id }) { d ->
                                val first = d.id == items.first().id; val last = d.id == items.last().id
                                val shape = RoundedCornerShape(topStart = if (first) 22.dp else 5.dp, topEnd = if (first) 22.dp else 5.dp, bottomStart = if (last) 22.dp else 5.dp, bottomEnd = if (last) 22.dp else 5.dp)
                                Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 2.dp).clip(shape).background(if (selected == d.id) MaterialTheme.colorScheme.secondaryContainer else Tok.card)) {
                                    Cell(d, selecting, d.id in picked, true, { open(d) }) { DocumentRow(d) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilter) FilterSheet(extra, { showFilter = false }) { extra = it }
    if (showSync) Sheet(L("Offline & Sync"), { showSync = false }, done = L("Fertig"), fullHeight = true) { Box(Modifier.weight(1f)) { OfflineSyncScreen(embedded = true) } }
    when (picker) {
        BulkPicker.TAGS -> TagPickerSheet(L("%d Dokumente taggen", picked.size), emptySet(), live = false, onDismiss = { picker = null }) { sync.bulkTags(picked.toList(), add = it.toList()) }
        BulkPicker.CORRESPONDENT -> ChoiceSheet(L("Korrespondent setzen"), library.correspondentItems, null, onDismiss = { picker = null }) { sync.bulkCorrespondent(picked.toList(), it) }
        BulkPicker.TYPE -> ChoiceSheet(L("Dokumenttyp setzen"), library.typeItems, null, onDismiss = { picker = null }) { sync.bulkType(picked.toList(), it) }
        null -> {}
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(L("%d Dokumente löschen?", picked.size)) },
        confirmButton = { TextButton(onClick = { sync.bulkDelete(picked.toList()); picked = emptySet(); selecting = false; confirmDelete = false }) { Text(L("In den Papierkorb"), color = Tok.red) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(L("Abbrechen")) } },
    )
}

/** Search bar of the main list; tapping it opens the full search. */
@Composable
private fun SearchPill(account: String, onSearch: () -> Unit, onAccount: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onSearch).padding(start = 18.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.Search, null, tint = Tok.secondary)
        Text(tr("Dokumente durchsuchen", "Search documents"), color = Tok.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Box(Modifier.size(34.dp).clip(CircleShape).background(Tok.accent).clickable(onClick = onAccount), contentAlignment = Alignment.Center) {
            Text(account.take(1).uppercase().ifEmpty { "L" }, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Quick filters above the list, plus a menu that jumps to saved views and other collections. */
@Composable
private fun FilterChips(filter: DocFilter, onChange: (DocFilter) -> Unit, onSource: (LibrarySource) -> Unit) {
    val library = LocalSession.current.library
    var sheet by remember { mutableStateOf<BulkPicker?>(null) }
    var views by remember { mutableStateOf(false) }

    @Composable fun chip(selected: Boolean, label: String, menu: Boolean = false, onClick: () -> Unit) = FilterChip(
        selected, onClick, label = { Text(label, maxLines = 1) },
        leadingIcon = if (selected) ({ Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }) else null,
        trailingIcon = if (menu) ({ Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp)) }) else null,
    )
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chip(!filter.isActive, L("Alle")) { onChange(DocFilter()) }
        chip(filter.favoritesOnly, L("Favoriten")) { onChange(filter.copy(favoritesOnly = !filter.favoritesOnly)) }
        chip(filter.documentType != null, library.type(filter.documentType)?.name ?: L("Typ"), menu = true) { sheet = BulkPicker.TYPE }
        chip(filter.correspondent != null, library.correspondent(filter.correspondent)?.name ?: L("Korrespondent"), menu = true) { sheet = BulkPicker.CORRESPONDENT }
        val only = filter.tagsAll.singleOrNull()?.let { library.tag(it)?.name }
        chip(filter.tagsAll.isNotEmpty(), only ?: L("Tags"), menu = true) { sheet = BulkPicker.TAGS }
        chip(filter.offlineOnly, "Offline") { onChange(filter.copy(offlineOnly = !filter.offlineOnly)) }
        Box {
            chip(false, tr("Ansichten", "Views"), menu = true) { views = true }
            DropdownMenu(views, { views = false }) {
                (listOf(LibrarySource.All, LibrarySource.Recent, LibrarySource.Favorites) + library.views.map { LibrarySource.View(it.id) }).forEach { s ->
                    DropdownMenuItem(text = { Text(s.title(library)) }, leadingIcon = { Icon(s.icon, null) }, onClick = { views = false; onSource(s) })
                }
            }
        }
    }
    when (sheet) {
        BulkPicker.TAGS -> TagPickerSheet(L("Tags"), filter.tagsAll, onDismiss = { sheet = null }) { onChange(filter.copy(tagsAll = it)) }
        BulkPicker.CORRESPONDENT -> ChoiceSheet(L("Korrespondent"), library.correspondentItems, filter.correspondent, onDismiss = { sheet = null }) { onChange(filter.copy(correspondent = it)) }
        BulkPicker.TYPE -> ChoiceSheet(L("Dokumenttyp"), library.typeItems, filter.documentType, onDismiss = { sheet = null }) { onChange(filter.copy(documentType = it)) }
        null -> {}
    }
}

/** A list cell: tap opens (or selects), long press shows the context menu (favorite, offline, delete). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Cell(d: Doc, selecting: Boolean, isPicked: Boolean, padded: Boolean, onTap: () -> Unit, content: @Composable () -> Unit) {
    val sync = LocalSession.current.sync
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().combinedClickable(onClick = onTap, onLongClick = { if (!selecting) menu = true })
                .then(if (padded) Modifier.padding(horizontal = 14.dp, vertical = 8.dp) else Modifier),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selecting) Icon(if (isPicked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null, tint = if (isPicked) Tok.accent else Tok.secondary)
            Box(Modifier.weight(1f)) { content() }
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text(if (d.isFavorite) L("Favorit entfernen") else L("Favorit")) }, leadingIcon = { Icon(if (d.isFavorite) Icons.Filled.StarBorder else Icons.Filled.Star, null) },
                onClick = { sync.toggleFavorite(d.id); menu = false })
            DropdownMenuItem(text = { Text(if (d.offline == OfflineState.PINNED) L("Nicht mehr offline halten") else L("Offline halten")) }, leadingIcon = { Icon(Icons.Filled.DownloadForOffline, null) },
                onClick = { sync.setPinned(d.id, d.offline != OfflineState.PINNED); menu = false })
            DropdownMenuItem(text = { Text(L("Löschen"), color = Tok.red) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Tok.red) },
                onClick = { sync.deleteDocument(d.id); menu = false })
        }
    }
}

