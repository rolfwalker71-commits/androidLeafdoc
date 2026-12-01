package ch.rolfwalker.leafdoc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.rolfwalker.leafdoc.app.AppModel
import ch.rolfwalker.leafdoc.app.DeepLink
import ch.rolfwalker.leafdoc.core.Fmt
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.store.DocFilter
import ch.rolfwalker.leafdoc.store.LibraryStore
import ch.rolfwalker.leafdoc.ui.screens.AccountScreen
import ch.rolfwalker.leafdoc.ui.screens.AppearanceScreen
import ch.rolfwalker.leafdoc.ui.screens.DashboardScreen
import ch.rolfwalker.leafdoc.ui.screens.DocumentDetailScreen
import ch.rolfwalker.leafdoc.ui.screens.DocumentListScreen
import ch.rolfwalker.leafdoc.ui.screens.InboxScreen
import ch.rolfwalker.leafdoc.ui.screens.ManageScreen
import ch.rolfwalker.leafdoc.ui.screens.MoreScreen
import ch.rolfwalker.leafdoc.ui.screens.OfflineSyncScreen
import ch.rolfwalker.leafdoc.ui.screens.PdfEditorScreen
import ch.rolfwalker.leafdoc.ui.screens.ScanFlow
import ch.rolfwalker.leafdoc.ui.screens.SearchScreen
import ch.rolfwalker.leafdoc.ui.screens.ShortcutsScreen
import ch.rolfwalker.leafdoc.ui.screens.TasksScreen
import ch.rolfwalker.leafdoc.ui.screens.TrashScreen

/** What the document list shows. */
sealed class LibrarySource {
    data object All : LibrarySource()
    data object Inbox : LibrarySource()
    data object Favorites : LibrarySource()
    data object Recent : LibrarySource()
    data object Offline : LibrarySource()
    data class View(val id: Int) : LibrarySource()
    data class TagSrc(val id: Int) : LibrarySource()
    data class CorrespondentSrc(val id: Int) : LibrarySource()
    data class TypeSrc(val id: Int) : LibrarySource()
    /** fixed set of documents with a title (e.g. «Ohne Korrespondent») */
    data class Docs(val ids: Set<Int>, val title: String) : LibrarySource()

    fun title(library: LibraryStore): String = when (this) {
        All -> L("Dokumente"); Inbox -> L("Inbox"); Favorites -> L("Favoriten"); Recent -> L("Zuletzt hinzugefügt"); Offline -> L("Offline verfügbar")
        is View -> library.views.firstOrNull { it.id == id }?.name ?: L("Ansicht")
        is TagSrc -> library.tag(id)?.name ?: L("Tag")
        is CorrespondentSrc -> library.correspondent(id)?.name ?: L("Korrespondent")
        is TypeSrc -> library.type(id)?.name ?: L("Typ")
        is Docs -> title
    }

    val icon: ImageVector
        get() = when (this) {
            All, is Docs -> Icons.Filled.FileCopy; Inbox -> Icons.Filled.Inbox; Favorites -> Icons.Filled.Star; Recent -> Icons.Filled.AccessTime
            Offline -> Icons.Filled.DownloadForOffline; is View -> Icons.Filled.FilterList; is TagSrc -> Icons.Filled.Label
            is CorrespondentSrc -> Icons.Filled.Person; is TypeSrc -> Icons.Filled.Description
        }

    val hue: Hue
        get() = when (this) {
            All, is Docs -> Hue.DOCUMENTS; Inbox -> Hue.INBOX; Favorites -> Hue.FAVORITES; Recent -> Hue.RECENT; Offline -> Hue.OFFLINE
            is View -> Hue.SAVED_VIEWS; is TagSrc -> Hue.TAGS; is CorrespondentSrc -> Hue.CORRESPONDENTS; is TypeSrc -> Hue.TYPES
        }

    /** Base filter of the source */
    fun baseFilter(library: LibraryStore): DocFilter = when (this) {
        All, Recent -> DocFilter()
        Inbox -> DocFilter(inboxOnly = true)
        Favorites -> DocFilter(favoritesOnly = true)
        Offline -> DocFilter(offlineOnly = true)
        is View -> DocFilter(rules = library.views.firstOrNull { it.id == id }?.rules ?: emptyList())
        is TagSrc -> DocFilter(tagsAll = setOf(id))
        is CorrespondentSrc -> DocFilter(correspondent = id)
        is TypeSrc -> DocFilter(documentType = id)
        is Docs -> DocFilter(ids = ids)
    }
}

enum class ManageKind {
    TAGS, CORRESPONDENTS, TYPES, PATHS, FIELDS;
    val title: String get() = when (this) { TAGS -> L("Tags"); CORRESPONDENTS -> L("Korrespondenten"); TYPES -> L("Dokumenttypen"); PATHS -> L("Speicherpfade"); FIELDS -> L("Benutzerdefinierte Felder") }
    val hue: Hue get() = when (this) { TAGS -> Hue.TAGS; CORRESPONDENTS -> Hue.CORRESPONDENTS; TYPES -> Hue.TYPES; PATHS -> Hue.PATHS; FIELDS -> Hue.FIELDS }
    val icon: ImageVector get() = when (this) { TAGS -> Icons.Filled.Label; CORRESPONDENTS -> Icons.Filled.People; TYPES -> Icons.Filled.Description; PATHS -> Icons.Filled.Folder; FIELDS -> Icons.Filled.TextFields }
}

sealed class Route {
    data class Doc(val id: Int) : Route()
    data class Source(val source: LibrarySource) : Route()
    data object OfflineSync : Route()
    data object Tasks : Route()
    data object Trash : Route()
    data object Account : Route()
    data object Dashboard : Route()
    data object Shortcuts : Route()
    data object Appearance : Route()
    data class Manage(val kind: ManageKind) : Route()
    data class Editor(val id: Int) : Route()
}

/** Central mapping route → screen, used by every navigation stack. */
@Composable
fun RouteView(route: Route) = when (route) {
    is Route.Doc -> DocumentDetailScreen(route.id)
    is Route.Source -> DocumentListScreen(route.source)
    Route.OfflineSync -> OfflineSyncScreen()
    Route.Tasks -> TasksScreen()
    Route.Trash -> TrashScreen()
    Route.Account -> AccountScreen()
    Route.Dashboard -> DashboardScreen()
    Route.Shortcuts -> ShortcutsScreen()
    Route.Appearance -> AppearanceScreen()
    is Route.Manage -> ManageScreen(route.kind)
    is Route.Editor -> PdfEditorScreen(route.id)
}

/** Phone or tablet layout depending on the width (size class). */
@Composable
fun MainView() {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) RegularRoot() else CompactRoot()
    }
}

// ---- phone ---------------------------------------------------------------------------------------------------------

private enum class Tab { DOCS, INBOX, SCAN, SEARCH, MORE }

@Composable
private fun CompactRoot() {
    val s = LocalSession.current
    var tab by rememberSaveable { mutableStateOf(Tab.DOCS) }
    var showScan by remember { mutableStateOf(false) }
    val stacks = remember { Tab.entries.associateWith { NavStack() } }

    fun open(link: DeepLink) {
        when (link) {
            is DeepLink.Document -> { tab = Tab.DOCS; stacks.getValue(Tab.DOCS).reset(Route.Doc(link.id)) }
            DeepLink.Inbox -> tab = Tab.INBOX
            is DeepLink.Search -> tab = Tab.SEARCH
            DeepLink.Scan -> showScan = true
            DeepLink.Dashboard -> { tab = Tab.MORE; stacks.getValue(Tab.MORE).reset(Route.Dashboard) }
        }
    }
    LaunchedEffect(AppModel.deepLink) { AppModel.deepLink?.let { open(it); AppModel.deepLink = null } }

    data class Item(val tab: Tab, val title: String, val icon: ImageVector, val hue: Hue)
    val items = listOf(
        Item(Tab.DOCS, L("Dokumente"), Icons.Filled.FileCopy, Hue.DOCUMENTS),
        Item(Tab.INBOX, L("Inbox"), Icons.Filled.Inbox, Hue.INBOX),
        Item(Tab.SCAN, L("Scannen"), Icons.Filled.DocumentScanner, Hue.SCAN),
        Item(Tab.SEARCH, L("Suche"), Icons.Filled.Search, Hue.SEARCH),
        Item(Tab.MORE, L("Mehr"), Icons.Filled.MoreHoriz, Hue.ACCOUNT),
    )
    Scaffold(
        containerColor = Tok.background,
        bottomBar = {
            NavigationBar(containerColor = Tok.card) {
                items.forEach { it ->
                    val c = it.hue.color
                    NavigationBarItem(
                        selected = tab == it.tab,
                        onClick = {
                            when {
                                it.tab == Tab.SCAN -> showScan = true
                                tab == it.tab -> stacks.getValue(it.tab).popToRoot()
                                else -> tab = it.tab
                            }
                        },
                        icon = {
                            val inbox = s.library.inboxCount
                            if (it.tab == Tab.INBOX && inbox > 0) BadgedBox(badge = { Badge { Text(Fmt.number(inbox)) } }) { Icon(it.icon, it.title, tint = c) }
                            else Icon(it.icon, it.title, tint = if (tab == it.tab) c else c.copy(alpha = 0.78f))
                        },
                        label = { Text(it.title, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = c.copy(alpha = 0.15f)),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            androidx.compose.runtime.key(tab) {
                NavHostStack(stacks.getValue(tab)) {
                    when (tab) {
                        Tab.DOCS, Tab.SCAN -> DocumentListScreen(LibrarySource.All)
                        Tab.INBOX -> InboxScreen()
                        Tab.SEARCH -> SearchScreen()
                        Tab.MORE -> MoreScreen()
                    }
                }
            }
        }
    }
    if (showScan) ScanFlow { showScan = false }
}

// ---- tablet --------------------------------------------------------------------------------------------------------

sealed class SidebarItem {
    data object Dashboard : SidebarItem()
    data class Source(val source: LibrarySource) : SidebarItem()
    data object Tasks : SidebarItem()
    data object Trash : SidebarItem()
    data object Offline : SidebarItem()
    data object More : SidebarItem()
}

/** Tablet: sidebar, list and detail side by side (NavigationSplitView on iPad). */
@Composable
private fun RegularRoot() {
    val s = LocalSession.current
    val library = s.library
    var selection by remember { mutableStateOf<SidebarItem>(SidebarItem.Dashboard) }
    var doc by remember { mutableStateOf<Int?>(null) }
    var showScan by remember { mutableStateOf(false) }
    val detailStack = remember { NavStack() }
    val pageStack = remember { NavStack() }

    LaunchedEffect(AppModel.deepLink) {
        when (val link = AppModel.deepLink ?: return@LaunchedEffect) {
            is DeepLink.Document -> { selection = SidebarItem.Source(LibrarySource.All); doc = link.id }
            DeepLink.Inbox -> selection = SidebarItem.Source(LibrarySource.Inbox)
            is DeepLink.Search -> selection = SidebarItem.Source(LibrarySource.All)
            DeepLink.Scan -> showScan = true
            DeepLink.Dashboard -> selection = SidebarItem.Dashboard
        }
        AppModel.deepLink = null
    }

    Row(Modifier.fillMaxSize().background(Tok.background)) {
        // Sidebar
        Column(Modifier.width(290.dp).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Leafdoc", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { showScan = true }) { Icon(Icons.Filled.DocumentScanner, L("Scannen"), tint = Tok.accent) }
            }
            LazyColumn(Modifier.weight(1f)) {
                item { SideRow(Icons.Filled.GridView, Hue.DASHBOARD, L("Dashboard"), selection == SidebarItem.Dashboard) { selection = SidebarItem.Dashboard; doc = null } }
                item { SideHeader(L("Bibliothek")) }
                listOf(LibrarySource.All, LibrarySource.Inbox, LibrarySource.Favorites, LibrarySource.Recent).forEach { src ->
                    item { SideRow(src.icon, src.hue, src.title(library), selection == SidebarItem.Source(src), if (src == LibrarySource.Inbox) library.inboxCount else 0) { selection = SidebarItem.Source(src); doc = null } }
                }
                val views = library.views.filter { it.showInSidebar }
                if (views.isNotEmpty()) {
                    item { SideHeader(L("Gespeicherte Ansichten")) }
                    items(views, key = { "v${it.id}" }) { v ->
                        val src = LibrarySource.View(v.id)
                        SideRow(src.icon, src.hue, v.name, selection == SidebarItem.Source(src)) { selection = SidebarItem.Source(src); doc = null }
                    }
                }
                item { SideHeader(L("Tags")) }
                items(library.rootTags.flatMap { listOf(it to 0) + library.children(it.id).map { c -> c to 1 } }, key = { "t${it.first.id}" }) { (t, depth) ->
                    val src = LibrarySource.TagSrc(t.id)
                    val sel = selection == SidebarItem.Source(src)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(10.dp)).background(if (sel) Tok.accent.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { selection = SidebarItem.Source(src); doc = null }.padding(start = 12.dp + 18.dp * depth, end = 12.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(t.color))
                        Text(t.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                item { SideHeader(L("Korrespondenten")) }
                items(library.correspondents.sortedByDescending { it.documentCount }.take(6), key = { "c${it.id}" }) { c ->
                    val src = LibrarySource.CorrespondentSrc(c.id)
                    SideRow(Icons.Filled.Person, Hue.CORRESPONDENTS, c.name, selection == SidebarItem.Source(src)) { selection = SidebarItem.Source(src); doc = null }
                }
                item { SideHeader(L("System")) }
                item { SideRow(Icons.Filled.Notifications, Hue.TASKS, L("Aufgaben"), selection == SidebarItem.Tasks) { selection = SidebarItem.Tasks } }
                item { SideRow(Icons.Filled.Delete, Hue.TRASH, L("Papierkorb"), selection == SidebarItem.Trash) { selection = SidebarItem.Trash } }
                item { SideRow(Icons.Filled.Autorenew, Hue.OFFLINE, L("Offline & Sync"), selection == SidebarItem.Offline, s.sync.pendingCount) { selection = SidebarItem.Offline } }
                item { SideRow(Icons.Filled.MoreHoriz, Hue.ACCOUNT, L("Mehr"), selection == SidebarItem.More) { selection = SidebarItem.More } }
            }
            SyncBanner(Modifier.padding(10.dp)) { selection = SidebarItem.Offline }
        }
        VerticalDivider(color = Tok.separator)
        val sel = selection
        if (sel is SidebarItem.Source) {
            Box(Modifier.width(400.dp).fillMaxHeight()) {
                androidx.compose.runtime.key(sel) {
                    CompositionLocalProvider(LocalNav provides NavStack()) { DocumentListScreen(sel.source, selected = doc, onSelect = { doc = it; detailStack.popToRoot() }) }
                }
            }
            VerticalDivider(color = Tok.separator)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                val d = doc
                androidx.compose.runtime.key(d) {
                    NavHostStack(detailStack) {
                        if (d != null) DocumentDetailScreen(d, wide = true)
                        else EmptyState(Icons.Filled.Description, L("Kein Dokument gewählt"), L("Wähle in der Liste ein Dokument."), Modifier.padding(top = 120.dp))
                    }
                }
            }
        } else {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                androidx.compose.runtime.key(sel) {
                    LaunchedEffect(Unit) { pageStack.popToRoot() }
                    NavHostStack(pageStack) {
                        when (sel) {
                            SidebarItem.Tasks -> TasksScreen()
                            SidebarItem.Trash -> TrashScreen()
                            SidebarItem.Offline -> OfflineSyncScreen()
                            SidebarItem.More -> MoreScreen()
                            else -> DashboardScreen()
                        }
                    }
                }
            }
        }
    }
    if (showScan) ScanFlow { showScan = false }
}

@Composable
private fun SideHeader(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Tok.secondary, modifier = Modifier.padding(start = 22.dp, top = 16.dp, bottom = 4.dp))

@Composable
private fun SideRow(icon: ImageVector, hue: Hue, title: String, selected: Boolean, badge: Int = 0, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) Tok.accent.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBadge(icon, hue, 26.dp)
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (badge > 0) Text(Fmt.number(badge), color = Tok.secondary)
    }
}
