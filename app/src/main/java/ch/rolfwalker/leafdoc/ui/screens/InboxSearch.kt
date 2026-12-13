package ch.rolfwalker.leafdoc.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.leafdoc.api.ApiSuggestions
import ch.rolfwalker.leafdoc.app.AppModel
import ch.rolfwalker.leafdoc.core.AppFormat
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.core.Prefs
import ch.rolfwalker.leafdoc.store.Doc
import ch.rolfwalker.leafdoc.store.DocFilter
import ch.rolfwalker.leafdoc.store.SortOption
import ch.rolfwalker.leafdoc.sync.setTags
import ch.rolfwalker.leafdoc.ui.Chip
import ch.rolfwalker.leafdoc.ui.DocThumbnail
import ch.rolfwalker.leafdoc.ui.EmptyState
import ch.rolfwalker.leafdoc.ui.Hue
import ch.rolfwalker.leafdoc.ui.HueRow
import ch.rolfwalker.leafdoc.ui.LibrarySource
import ch.rolfwalker.leafdoc.ui.ListRow
import ch.rolfwalker.leafdoc.ui.LocalNav
import ch.rolfwalker.leafdoc.ui.LocalSession
import ch.rolfwalker.leafdoc.ui.Route
import ch.rolfwalker.leafdoc.ui.RowDivider
import ch.rolfwalker.leafdoc.ui.Screen
import ch.rolfwalker.leafdoc.ui.SearchField
import ch.rolfwalker.leafdoc.ui.SyncBanner
import ch.rolfwalker.leafdoc.ui.TagChip
import ch.rolfwalker.leafdoc.ui.TagChips
import ch.rolfwalker.leafdoc.ui.Tok
import ch.rolfwalker.leafdoc.ui.section
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---- inbox ---------------------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen() {
    val session = LocalSession.current
    val library = session.library
    val sync = session.sync
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val docs = library.inboxDocs

    Screen(L("Inbox"), actions = {
        if (docs.isNotEmpty()) IconButton(onClick = { docs.forEach { d -> sync.setTags(d.id, d.tags.filter { it !in library.inboxTagIds }) } }) {
            Icon(Icons.Filled.CheckCircle, L("Alle erledigt"), tint = Tok.accent)
        }
    }) { pad ->
        PullToRefreshBox(refreshing, { scope.launch { refreshing = true; sync.sync(manual = true); refreshing = false } }, Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
            if (docs.isEmpty()) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    VSpacer(40)
                    Illustration(IllustrationKind.INBOX_ZERO, 200.dp)
                    EmptyState(Icons.Filled.Inbox, L("Inbox ist leer"), L("Neue Dokumente aus Scan, E-Mail und Consume-Ordner erscheinen hier."))
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { SyncBanner { nav.push(Route.OfflineSync) } }
                    items(docs, key = { it.id }) { InboxCard(it) }
                }
            }
        }
    }
}

@Composable
private fun VSpacer(dp: Int) = androidx.compose.foundation.layout.Spacer(Modifier.size(dp.dp))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InboxCard(doc: Doc) {
    val session = LocalSession.current
    val library = session.library
    val sync = session.sync
    val nav = LocalNav.current
    var suggestion by remember { mutableStateOf<ApiSuggestions?>(null) }
    LaunchedEffect(doc.id) { if (sync.network.isOnline) suggestion = runCatching { sync.api.suggestions(doc.id) }.getOrNull() }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tok.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().clickable { nav.push(Route.Doc(doc.id)) }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DocThumbnail(doc.id, Modifier.width(60.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(doc.title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text(L("%s · %s · %d S.", library.correspondent(doc.correspondent)?.name ?: L("Unbekannt"), AppFormat.shortDay(doc.created), doc.pageCount),
                    fontSize = 13.sp, color = Tok.secondary)
                TagChips(doc.tags, max = 4)
            }
        }
        val s = suggestion
        if (s != null && s.hasContent) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Tok.background).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AutoAwesome, null, tint = Tok.secondary, modifier = Modifier.size(14.dp))
                    Text(L("Vorschlag"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Tok.secondary)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.correspondents?.firstOrNull()?.let { library.correspondent(it) }?.let { Chip(it.name, small = true) }
                    s.documentTypes?.firstOrNull()?.let { library.type(it) }?.let { Chip(it.name, small = true) }
                    (s.tags ?: emptyList()).take(3).mapNotNull { library.tag(it) }.forEach { TagChip(it) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val done = { sync.setTags(doc.id, doc.tags.filter { it !in library.inboxTagIds }) }
            if (s != null && s.hasContent) {
                Button(onClick = { applySuggestion(session, doc, s) }, Modifier.weight(1f)) {
                    Icon(Icons.Filled.AutoAwesome, null, Modifier.size(18.dp)); Text(" " + L("Übernehmen"))
                }
                FilledTonalButton(onClick = done) { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)); Text(" " + L("Erledigt")) }
            } else Button(onClick = done, Modifier.weight(1f)) { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)); Text(" " + L("Erledigt")) }
        }
    }
}

// ---- search --------------------------------------------------------------------------------------------------------

@Composable
fun SearchScreen() {
    val session = LocalSession.current
    val library = session.library
    val sync = session.sync
    val nav = LocalNav.current
    var query by remember { mutableStateOf("") }
    var local by remember { mutableStateOf<List<Doc>>(emptyList()) }
    var serverIds by remember { mutableStateOf<List<Int>>(emptyList()) }
    val recent = Prefs.string("recentSearches")?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()

    LaunchedEffect(AppModel.pendingSearch) { AppModel.pendingSearch?.let { query = it; AppModel.pendingSearch = null } }
    LaunchedEffect(query, library.revision) {
        val q = query.trim()
        if (q.isEmpty()) { local = emptyList(); serverIds = emptyList(); return@LaunchedEffect }
        delay(250)
        val matches = withContext(Dispatchers.IO) { sync.db.contentMatches(q) }
        local = library.documents(DocFilter(query = q), SortOption.CREATED, matches)
        serverIds = if (q.length >= 3 && sync.network.isOnline) runCatching { sync.api.search(q) }.getOrDefault(emptyList()).map { it.id } else emptyList()
    }
    fun remember(q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        Prefs.set("recentSearches", (listOf(t) + recent.filter { it != t }).take(6).joinToString("\n"))
    }
    val results = (local + serverIds.mapNotNull { library.doc(it) }).distinctBy { it.id }

    Screen(L("Suche")) { pad ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 24.dp)) {
            item { SearchField(query, { query = it }, L("Titel, Inhalt, Korrespondent"), onSubmit = { remember(query) }) }
            item {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val online = sync.network.isOnline
                    Text(if (online) L("Server") else L("Lokal"), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(CircleShape).background((if (online) Tok.accent else Tok.orange).copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 2.dp))
                    Text(if (online) L("Volltext auf dem Server, zusätzlich lokal") else L("Lokaler Volltext · %d Dokumente", library.docs.size), fontSize = 12.sp, color = Tok.secondary)
                }
            }
            if (query.isBlank()) {
                if (recent.isNotEmpty()) section(L("Zuletzt gesucht")) {
                    recent.forEachIndexed { i, r ->
                        if (i > 0) RowDivider(54.dp)
                        HueRow(Icons.Filled.AccessTime, Hue.RECENT, r, chevron = false) { query = r }
                    }
                }
                section(L("Vorschläge")) {
                    HueRow(Icons.Filled.Inbox, Hue.INBOX, L("Inbox")) { nav.push(Route.Source(LibrarySource.Inbox)) }
                    RowDivider(54.dp)
                    HueRow(Icons.Filled.Star, Hue.FAVORITES, L("Favoriten")) { nav.push(Route.Source(LibrarySource.Favorites)) }
                }
            } else if (results.isEmpty()) {
                item { EmptyState(Icons.Filled.Search, L("Keine Treffer"), L("Für «%s» wurde nichts gefunden.", query)) }
            } else {
                section(L("%d Treffer", results.size)) {
                    results.forEachIndexed { i, d ->
                        if (i > 0) RowDivider(68.dp)
                        Row(Modifier.fillMaxWidth().clickable { remember(query); nav.push(Route.Doc(d.id)) }.padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DocThumbnail(d.id, Modifier.width(40.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(d.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text("${library.correspondent(d.correspondent)?.name ?: "—"} · ${AppFormat.shortDay(d.created)}", fontSize = 12.sp, color = Tok.secondary)
                                val ex = excerpt(sync.db.content(d.id), query.trim())
                                if (ex.isNotEmpty()) Text(ex, fontSize = 12.sp, color = Tok.secondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Text excerpt around the hit, with the hit highlighted. */
@Composable
private fun excerpt(text: String, q: String): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")
    val i = text.indexOf(q, ignoreCase = true)
    if (i < 0) return AnnotatedString(text.take(120))
    val start = maxOf(0, i - 40); val end = minOf(text.length, i + q.length + 80)
    val prefix = if (start > 0) "…" else ""
    val body = text.substring(start, end)
    val hl = Tok.yellow.copy(alpha = 0.5f); val label = Tok.label
    return buildAnnotatedString {
        append(prefix)
        val j = body.indexOf(q, ignoreCase = true)
        append(body.substring(0, j))
        pushStyle(SpanStyle(background = hl, color = label)); append(body.substring(j, j + q.length)); pop()
        append(body.substring(j + q.length)); append("…")
    }
}

