package ch.rolfwalker.leafdoc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import ch.rolfwalker.leafdoc.ui.screens.Illustration
import ch.rolfwalker.leafdoc.ui.screens.IllustrationKind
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.graphics.vector.ImageVector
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
    data object Search : Route()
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
    Route.Search -> SearchScreen()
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

private enum class Tab { DOCS, INBOX, DASHBOARD, MORE }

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
            is DeepLink.Search -> { tab = Tab.DOCS; stacks.getValue(Tab.DOCS).reset(Route.Search) }
            DeepLink.Scan -> showScan = true
            DeepLink.Dashboard -> { tab = Tab.DASHBOARD; stacks.getValue(Tab.DASHBOARD).popToRoot() }
        }
    }
    LaunchedEffect(AppModel.deepLink) { AppModel.deepLink?.let { open(it); AppModel.deepLink = null } }

    data class Item(val tab: Tab, val title: String, val icon: ImageVector, val selectedIcon: ImageVector)
    val items = listOf(
        Item(Tab.DOCS, L("Dokumente"), Icons.Outlined.Description, Icons.Filled.Description),
        Item(Tab.INBOX, L("Inbox"), Icons.Outlined.Inbox, Icons.Filled.Inbox),
        Item(Tab.DASHBOARD, L("Dashboard"), Icons.Outlined.SpaceDashboard, Icons.Filled.SpaceDashboard),
        Item(Tab.MORE, L("Mehr"), Icons.Filled.MoreHoriz, Icons.Filled.MoreHoriz),
    )
    Scaffold(
        containerColor = Tok.background,
        bottomBar = {
            NavigationBar {
                items.forEach { item ->
                    val icon = if (tab == item.tab) item.selectedIcon else item.icon
                    NavigationBarItem(
                        selected = tab == item.tab,
                        onClick = { if (tab == item.tab) stacks.getValue(item.tab).popToRoot() else tab = item.tab },
                        icon = {
                            val inbox = s.library.inboxCount
                            if (item.tab == Tab.INBOX && inbox > 0) BadgedBox(badge = { Badge { Text(Fmt.number(inbox)) } }) { Icon(icon, item.title) }
                            else Icon(icon, item.title)
                        },
                        label = { Text(item.title, maxLines = 1) },
                    )
                }
            }
        },
    ) { pad ->
        val below = PaddingValues(bottom = pad.calculateBottomPadding())
        Box(Modifier.fillMaxSize().padding(below).consumeWindowInsets(below)) {
            CompositionLocalProvider(LocalScanAction provides { showScan = true }) {
                androidx.compose.runtime.key(tab) {
                    NavHostStack(stacks.getValue(tab)) {
                        when (tab) {
                            Tab.DOCS -> DocumentListScreen(LibrarySource.All)
                            Tab.INBOX -> InboxScreen()
                            Tab.DASHBOARD -> DashboardScreen()
                            Tab.MORE -> MoreScreen()
                        }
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
        NavigationRail(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            header = { FloatingActionButton(onClick = { showScan = true }) { Icon(Icons.Filled.DocumentScanner, L("Scannen")) } },
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                @Composable fun entry(item: SidebarItem, selected: Boolean, title: String, icon: ImageVector, badge: Int = 0) =
                    NavigationRailItem(
                        selected = selected,
                        onClick = { selection = item; doc = null },
                        icon = { if (badge > 0) BadgedBox(badge = { Badge { Text(Fmt.number(badge)) } }) { Icon(icon, null) } else Icon(icon, null) },
                        label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                val current = selection
                val inInbox = current == SidebarItem.Source(LibrarySource.Inbox)
                entry(SidebarItem.Source(LibrarySource.All), current is SidebarItem.Source && !inInbox, L("Dokumente"), Icons.Filled.Description)
                entry(SidebarItem.Source(LibrarySource.Inbox), inInbox, L("Inbox"), Icons.Filled.Inbox, library.inboxCount)
                entry(SidebarItem.Dashboard, current == SidebarItem.Dashboard, L("Dashboard"), Icons.Filled.SpaceDashboard)
                entry(SidebarItem.Tasks, current == SidebarItem.Tasks, L("Aufgaben"), Icons.Filled.Notifications)
                entry(SidebarItem.Offline, current == SidebarItem.Offline, "Sync", Icons.Filled.Autorenew, s.sync.pendingCount)
                entry(SidebarItem.Trash, current == SidebarItem.Trash, L("Papierkorb"), Icons.Filled.Delete)
                entry(SidebarItem.More, current == SidebarItem.More, L("Mehr"), Icons.Filled.MoreHoriz)
            }
        }
        val sel = selection
        if (sel is SidebarItem.Source) {
            Box(Modifier.width(400.dp).fillMaxHeight()) {
                androidx.compose.runtime.key(sel) {
                    CompositionLocalProvider(LocalNav provides NavStack()) {
                        DocumentListScreen(sel.source, selected = doc, onSelect = { doc = it; detailStack.popToRoot() }, onSource = { selection = SidebarItem.Source(it); doc = null })
                    }
                }
            }
            VerticalDivider(color = Tok.separator)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                val d = doc
                androidx.compose.runtime.key(d) {
                    NavHostStack(detailStack) {
                        if (d != null) DocumentDetailScreen(d, wide = true)
                        else Column(Modifier.fillMaxSize().padding(top = 100.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Illustration(IllustrationKind.NO_SELECTION, 180.dp)
                            EmptyState(Icons.Filled.Description, L("Kein Dokument gewählt"), L("Wähle in der Liste ein Dokument."))
                        }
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
