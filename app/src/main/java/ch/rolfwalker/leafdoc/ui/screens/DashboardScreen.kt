package ch.rolfwalker.leafdoc.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LabelOff
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.leafdoc.core.AppFormat
import ch.rolfwalker.leafdoc.core.Fmt
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.store.DashboardWidget
import ch.rolfwalker.leafdoc.store.LibraryStore
import ch.rolfwalker.leafdoc.store.SavedView
import ch.rolfwalker.leafdoc.ui.DocThumbnail
import ch.rolfwalker.leafdoc.ui.EmptyState
import ch.rolfwalker.leafdoc.ui.Hue
import ch.rolfwalker.leafdoc.ui.IconBadge
import ch.rolfwalker.leafdoc.ui.LibrarySource
import ch.rolfwalker.leafdoc.ui.ListRow
import ch.rolfwalker.leafdoc.ui.LocalNav
import ch.rolfwalker.leafdoc.ui.LocalSession
import ch.rolfwalker.leafdoc.ui.Route
import ch.rolfwalker.leafdoc.ui.RowDivider
import ch.rolfwalker.leafdoc.ui.Screen
import ch.rolfwalker.leafdoc.ui.Section
import ch.rolfwalker.leafdoc.ui.Sheet
import ch.rolfwalker.leafdoc.ui.Tok
import kotlinx.coroutines.launch

private sealed class DashItem(val key: String) {
    class Widget(val w: DashboardWidget) : DashItem(w.raw)
    class View(val v: SavedView) : DashItem("view${v.id}")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen() {
    val session = LocalSession.current
    val library = session.library
    val sync = session.sync
    val dashboard = session.dashboard
    val scope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    val items = dashboard.widgets.flatMap { w ->
        when {
            w == DashboardWidget.SAVED_VIEWS -> dashboard.shownViews(library.views).map { DashItem.View(it) }
            w == DashboardWidget.CLEANUP && library.withoutCorrespondent.isEmpty() && library.withoutType.isEmpty() && library.withoutTags.isEmpty() && library.futureDated.isEmpty() -> emptyList()
            else -> listOf(DashItem.Widget(w))
        }
    }
    LaunchedEffect(sync.lastSync, sync.network.isOnline, dashboard.config.savedViewIds) {
        dashboard.refreshViews(dashboard.shownViews(library.views), sync.api, sync.network.isOnline)
    }

    Screen(L("Dashboard"), actions = { IconButton(onClick = { showSettings = true }) { Icon(Icons.Filled.Tune, L("Anpassen")) } }) { pad ->
        PullToRefreshBox(refreshing, { scope.launch { refreshing = true; sync.sync(manual = true); refreshing = false } }, Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
            if (items.isEmpty()) EmptyState(Icons.Filled.GridView, L("Keine Karten"), L("Wähle in den Einstellungen, was das Dashboard zeigen soll."), Modifier.padding(top = 60.dp))
            else LazyVerticalStaggeredGrid(
                StaggeredGridCells.Adaptive(320.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalItemSpacing = 14.dp,
            ) {
                items(items, key = { it.key }) { item ->
                    when (item) {
                        is DashItem.Widget -> DashboardCard(item.w.title, item.w.icon, item.w.hue) { CardContent(item.w) }
                        is DashItem.View -> SavedViewCard(item.v)
                    }
                }
            }
        }
    }
    if (showSettings) DashboardSettingsSheet { showSettings = false }
}

/** Frame of a card with title */
@Composable
fun DashboardCard(title: String, icon: ImageVector, hue: Hue, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Tok.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(icon, hue, 26.dp); Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        content()
    }
}

@Composable
private fun ColumnScope.CardContent(w: DashboardWidget) {
    val library = LocalSession.current.library
    when (w) {
        DashboardWidget.STATS -> StatsCard()
        DashboardWidget.YEARLY -> YearlyCard()
        DashboardWidget.INBOX -> InboxCard()
        DashboardWidget.RECENT -> RecentCard()
        DashboardWidget.SAVED_VIEWS -> {}
        DashboardWidget.TOP_CORRESPONDENTS -> RankingCard(library.topCorrespondents()) { Route.Source(LibrarySource.CorrespondentSrc(it)) }
        DashboardWidget.TOP_TYPES -> RankingCard(library.topTypes()) { Route.Source(LibrarySource.TypeSrc(it)) }
        DashboardWidget.TOP_TAGS -> RankingCard(library.topTags()) { Route.Source(LibrarySource.TagSrc(it)) }
        DashboardWidget.CLEANUP -> CleanupCard()
        DashboardWidget.STORAGE -> StorageCard()
    }
}

/** A saved view with count and the newest documents as preview */
@Composable
private fun SavedViewCard(view: SavedView) {
    val session = LocalSession.current
    val library = session.library
    val nav = LocalNav.current
    val docs = (session.dashboard.viewResults[view.id]?.mapNotNull { library.doc(it) } ?: library.apply(view)).sortedByDescending { it.created }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Tok.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().clickable { nav.push(Route.Source(LibrarySource.View(view.id))) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Filled.FilterList, Hue.SAVED_VIEWS, 26.dp)
            Text(view.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text(Fmt.number(docs.size), color = Tok.secondary)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Tok.tertiary)
        }
        if (docs.isEmpty()) Text(L("Keine Dokumente"), fontSize = 13.sp, color = Tok.secondary)
        else ThumbStrip(docs.take(6).map { it.id }, showDate = true)
    }
}

@Composable
private fun ThumbStrip(ids: List<Int>, showDate: Boolean) {
    val library = LocalSession.current.library
    val nav = LocalNav.current
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ids.mapNotNull { library.doc(it) }.forEach { d ->
            Column(Modifier.width(84.dp).clickable { nav.push(Route.Doc(d.id)) }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DocThumbnail(d.id, Modifier.width(84.dp))
                Text(d.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (showDate) Text(AppFormat.shortDay(d.created), fontSize = 11.sp, color = Tok.secondary)
            }
        }
    }
}

@Composable
private fun StatsCard() {
    val library = LocalSession.current.library
    @Composable fun tile(value: String, label: String, m: Modifier) = Column(m) {
        Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif, maxLines = 1)
        Text(label, fontSize = 13.sp, color = Tok.secondary)
    }
    Row(Modifier.fillMaxWidth()) { tile(Fmt.number(library.docs.size), L("Dokumente"), Modifier.weight(1f)); tile(Fmt.number(library.addedSince(30)), L("Neu in 30 Tagen"), Modifier.weight(1f)) }
    Row(Modifier.fillMaxWidth()) { tile(Fmt.number(library.totalPages), L("Seiten"), Modifier.weight(1f)); tile(Fmt.number(library.correspondents.size), L("Korrespondenten"), Modifier.weight(1f)) }
}

/** Bar chart of documents per year. */
@Composable
private fun YearlyCard() {
    val years = LocalSession.current.library.documentsPerYear()
    val max = (years.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
    val accent = Tok.accent
    Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        years.forEach { y ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Text(Fmt.number(y.count), fontSize = 10.sp, color = Tok.secondary)
                Box(Modifier.fillMaxWidth().fillMaxHeight(0.78f * y.count / max + 0.01f).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.75f), accent))))
                Text(y.name.takeLast(2).let { "’$it" }, fontSize = 10.sp, color = Tok.secondary)
            }
        }
    }
}

@Composable
private fun InboxCard() {
    val library = LocalSession.current.library
    val nav = LocalNav.current
    val docs = library.inboxDocs
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(Fmt.number(docs.size), fontSize = 40.sp, fontWeight = FontWeight.Bold)
        Text(if (docs.isEmpty()) L("Alles erledigt") else L("offen"), color = Tok.secondary, modifier = Modifier.padding(bottom = 8.dp).weight(1f))
        if (docs.isNotEmpty()) Text(L("Alle"), color = Tok.accent, modifier = Modifier.padding(bottom = 8.dp).clickable { nav.push(Route.Source(LibrarySource.Inbox)) })
    }
    docs.take(3).forEach { d ->
        Row(Modifier.fillMaxWidth().clickable { nav.push(Route.Doc(d.id)) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DocThumbnail(d.id, Modifier.width(28.dp))
            Column(Modifier.weight(1f)) {
                Text(d.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(library.correspondent(d.correspondent)?.name ?: "", fontSize = 12.sp, color = Tok.secondary)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Tok.tertiary)
        }
    }
}

@Composable
private fun RecentCard() {
    val library = LocalSession.current.library
    ThumbStrip(library.docs.sortedByDescending { it.added }.take(8).map { it.id }, showDate = false)
}

/** Ranking with bars (correspondents, types, tags) */
@Composable
private fun RankingCard(items: List<LibraryStore.NamedCount>, route: (Int) -> Route) {
    val nav = LocalNav.current
    val max = (items.maxOfOrNull { it.count } ?: 1).toFloat()
    val accent = Tok.accent
    items.forEach { item ->
        Column(Modifier.fillMaxWidth().let { m -> item.refId?.let { id -> m.clickable { nav.push(route(id)) } } ?: m }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row { Text(item.name, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Text(Fmt.number(item.count), color = Tok.secondary) }
            Box(Modifier.fillMaxWidth(item.count / max).height(5.dp).clip(CircleShape).background(accent.copy(alpha = 0.7f)))
        }
    }
    if (items.isEmpty()) Text(L("Noch keine Daten"), fontSize = 13.sp, color = Tok.secondary)
}

@Composable
private fun CleanupCard() {
    val library = LocalSession.current.library
    val nav = LocalNav.current
    @Composable fun row(title: String, ids: List<Int>, icon: ImageVector) {
        if (ids.isEmpty()) return
        Row(Modifier.fillMaxWidth().clickable { nav.push(Route.Source(LibrarySource.Docs(ids.toSet(), title))) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(icon, Hue.WARNING, 24.dp)
            Text(title, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(Fmt.number(ids.size), color = Tok.secondary)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Tok.tertiary)
        }
    }
    row(L("Ohne Korrespondent"), library.withoutCorrespondent.map { it.id }, Icons.Filled.PersonOff)
    row(L("Ohne Dokumenttyp"), library.withoutType.map { it.id }, Icons.Filled.Description)
    row(L("Ohne Tags"), library.withoutTags.map { it.id }, Icons.Filled.LabelOff)
    row(L("Datum in der Zukunft"), library.futureDated.map { it.id }, Icons.Filled.CalendarMonth)
}

@Composable
private fun StorageCard() {
    val session = LocalSession.current
    val sync = session.sync
    val library = session.library
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    sync.fileRevision
    val files = sync.files.bytes("files")
    val limit = sync.settings.maxCacheMB.toLong() * 1_000_000
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(Fmt.bytes(files), fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(L("von %s", Fmt.bytes(limit)), fontSize = 13.sp, color = Tok.secondary, modifier = Modifier.padding(bottom = 5.dp))
    }
    LinearProgressIndicator({ (files.toFloat() / limit.coerceAtLeast(1)).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
    Text(L("%d von %d Dokumenten offline · %d Änderungen warten", sync.offlineCount, library.docs.size, sync.pendingCount), fontSize = 13.sp, color = Tok.secondary)
    if (sync.lastSummary.isNotEmpty()) Text(sync.lastSummary, fontSize = 12.sp, color = Tok.secondary)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = { nav.push(Route.OfflineSync) }) { Text(L("Regeln")) }
        Button(onClick = { scope.launch { sync.sync(manual = true) } }, enabled = sync.network.isOnline && !sync.isSyncing) {
            Icon(Icons.Filled.Autorenew, null, Modifier.size(16.dp)); Text(" " + L("Jetzt sync."))
        }
    }
}

/** Dashboard settings: which cards, in which order, and which saved views. */
@Composable
private fun DashboardSettingsSheet(onDismiss: () -> Unit) {
    val session = LocalSession.current
    val dashboard = session.dashboard
    val library = session.library
    Sheet(L("Dashboard anpassen"), onDismiss, done = L("Fertig"), fullHeight = true) {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Section(L("Angezeigt"), tr2("Pfeile zum Sortieren, Minus zum Entfernen.", "Arrows to reorder, minus to remove.")) {
                    val list = dashboard.widgets
                    list.forEachIndexed { i, w ->
                        if (i > 0) RowDivider(54.dp)
                        ListRow(w.title, leading = { IconBadge(w.icon, w.hue, 26.dp) }, trailing = {
                            Row {
                                IconButton(onClick = { dashboard.setWidgets(list.toMutableList().apply { add(i - 1, removeAt(i)) }) }, enabled = i > 0) { Icon(Icons.Filled.ArrowUpward, null) }
                                IconButton(onClick = { dashboard.setWidgets(list.toMutableList().apply { add(i + 1, removeAt(i)) }) }, enabled = i < list.lastIndex) { Icon(Icons.Filled.ArrowDownward, null) }
                                IconButton(onClick = { dashboard.setEnabled(w, false) }) { Icon(Icons.Filled.RemoveCircle, null, tint = Tok.red) }
                            }
                        })
                    }
                }
            }
            val hidden = DashboardWidget.entries.filter { !dashboard.isEnabled(it) }
            if (hidden.isNotEmpty()) item {
                Section(L("Verfügbar")) {
                    hidden.forEachIndexed { i, w ->
                        if (i > 0) RowDivider(54.dp)
                        ListRow(w.title, leading = { IconBadge(w.icon, w.hue, 26.dp) }, trailing = { Icon(Icons.Filled.Add, null, tint = Tok.accent) }) { dashboard.setEnabled(w, true) }
                    }
                }
            }
            if (library.views.isNotEmpty()) item {
                val shown = dashboard.shownViews(library.views).map { it.id }.toSet()
                Section(L("Gespeicherte Ansichten"), L("Markierte Ansichten erscheinen als Karte mit ihren neuesten Dokumenten. Die Karte «Gespeicherte Ansichten» muss dafür angezeigt werden.")) {
                    library.views.forEachIndexed { i, v ->
                        if (i > 0) RowDivider()
                        ListRow(v.name, trailing = { if (v.id in shown) Icon(Icons.Filled.Check, null, tint = Tok.accent) }) { dashboard.toggleView(v.id, library.views) }
                    }
                }
            }
        }
    }
}

private fun tr2(de: String, en: String) = ch.rolfwalker.leafdoc.core.tr(de, en)
