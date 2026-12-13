package ch.rolfwalker.leafdoc.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ViewSidebar
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import ch.rolfwalker.leafdoc.api.ApiError
import ch.rolfwalker.leafdoc.api.ApiSuggestions
import ch.rolfwalker.leafdoc.api.userText
import ch.rolfwalker.leafdoc.core.AppFormat
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.core.Prefs
import ch.rolfwalker.leafdoc.core.tr
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Close
import ch.rolfwalker.leafdoc.store.Doc
import ch.rolfwalker.leafdoc.store.OfflineState
import ch.rolfwalker.leafdoc.sync.addNote
import ch.rolfwalker.leafdoc.sync.deleteDocument
import ch.rolfwalker.leafdoc.sync.deleteNote
import ch.rolfwalker.leafdoc.sync.setAsn
import ch.rolfwalker.leafdoc.sync.setCorrespondent
import ch.rolfwalker.leafdoc.sync.setCreated
import ch.rolfwalker.leafdoc.sync.setCustomField
import ch.rolfwalker.leafdoc.sync.setStoragePath
import ch.rolfwalker.leafdoc.sync.setTags
import ch.rolfwalker.leafdoc.sync.setTitle
import ch.rolfwalker.leafdoc.sync.setType
import ch.rolfwalker.leafdoc.sync.toggleFavorite
import ch.rolfwalker.leafdoc.ui.Chip
import ch.rolfwalker.leafdoc.ui.EmptyState
import ch.rolfwalker.leafdoc.ui.FlashHost
import ch.rolfwalker.leafdoc.ui.ListRow
import ch.rolfwalker.leafdoc.ui.LocalNav
import ch.rolfwalker.leafdoc.ui.LocalSession
import ch.rolfwalker.leafdoc.ui.Route
import ch.rolfwalker.leafdoc.ui.RowDivider
import ch.rolfwalker.leafdoc.ui.Screen
import ch.rolfwalker.leafdoc.ui.TagChip
import ch.rolfwalker.leafdoc.ui.Tok
import ch.rolfwalker.leafdoc.ui.ValueRow
import ch.rolfwalker.leafdoc.ui.rememberFlash
import ch.rolfwalker.leafdoc.ui.section
import kotlinx.coroutines.launch
import java.io.File

private enum class DetailSheet { TAGS, CORRESPONDENT, TYPE, PATH }

@Composable
fun DocumentDetailScreen(id: Int, wide: Boolean = false) {
    val session = LocalSession.current
    val library = session.library
    val sync = session.sync
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val flash = rememberFlash()

    val doc = library.doc(id)
    if (doc == null) {
        Screen(L("Dokument")) { pad ->
            EmptyState(Icons.Filled.Description, L("Dokument nicht gefunden"), L("Es wurde gelöscht oder noch nicht geladen."), Modifier.padding(top = pad.calculateTopPadding() + 60.dp))
        }
        return
    }

    var file by remember { mutableStateOf<File?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var sheet by remember { mutableStateOf<DetailSheet?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var suggestion by remember { mutableStateOf<ApiSuggestions?>(null) }
    var showPanel by remember { mutableStateOf(Prefs.bool("detailPanelOpen")) }
    var fullscreen by remember { mutableStateOf(false) }
    val token = "${doc.id}-${doc.modified}-${doc.pageCount}"

    LaunchedEffect(token) {
        loadError = null
        try { file = sync.ensureFile(id) } catch (e: Exception) {
            file = null
            loadError = if (e is ApiError.Offline) L("Dieses Dokument ist nur online verfügbar. Metadaten bleiben bearbeitbar.") else e.userText
        }
    }
    LaunchedEffect(doc.id) {
        if (sync.network.isOnline && doc.tags.any { it in library.inboxTagIds }) suggestion = runCatching { sync.api.suggestions(doc.id) }.getOrNull()
    }

    val preview: @Composable (Modifier) -> Unit = { m ->
        val f = file
        when {
            // Inline preview: tap or the button opens the PDF full screen (zoom, all pages)
            f != null -> Box(m) {
                PdfView(f, token, Modifier.fillMaxSize(), onTap = { fullscreen = true })
                androidx.compose.material3.FilledTonalIconButton(onClick = { fullscreen = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)) {
                    Icon(Icons.Filled.Fullscreen, tr("Vollbild", "Full screen"))
                }
            }
            loadError != null -> Box(m, contentAlignment = Alignment.Center) {
                EmptyState(if (sync.network.isOnline) Icons.Filled.Warning else Icons.Filled.CloudOff,
                    if (sync.network.isOnline) L("Laden fehlgeschlagen") else L("Nicht auf dem Gerät"), loadError)
            }
            else -> Box(m, contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { CircularProgressIndicator(); Text(L("Lade Dokument…"), color = Tok.secondary) }
            }
        }
    }

    Screen(
        title = doc.title,
        actions = {
            if (wide) IconButton(onClick = { showPanel = !showPanel; Prefs.set("detailPanelOpen", showPanel) }) {
                Icon(if (showPanel) Icons.Filled.ViewSidebar else Icons.Filled.Info, if (showPanel) L("Details ausblenden") else L("Details einblenden"))
            }
            IconButton(onClick = { sync.toggleFavorite(doc.id) }) {
                Icon(if (doc.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder, L("Favorit"), tint = if (doc.isFavorite) Tok.yellow else Tok.accent)
            }
            file?.let { f -> IconButton(onClick = { fullscreen = true }) { Icon(Icons.Filled.Fullscreen, tr("Vollbild", "Full screen")) } }
            if (wide) file?.let { f -> IconButton(onClick = { shareFile(ctx, f, doc.title) }) { Icon(Icons.Filled.Share, L("Teilen")) } }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    preview(Modifier.weight(1f).fillMaxHeight())
                    AnimatedVisibility(showPanel, enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {
                        LazyColumn(Modifier.width(400.dp).fillMaxHeight().background(Tok.background), contentPadding = PaddingValues(bottom = 24.dp)) {
                            form(doc, suggestion, { suggestion = null; flash.show(L("Vorschlag übernommen")) }, { sheet = it }, { confirmDelete = true },
                                { scope.launch { createShareLink(ctx, sync.api, doc.id, flash::show) } }, { nav.push(Route.Editor(doc.id)) }, null)
                        }
                    }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = pad.calculateBottomPadding() + 96.dp)) {
                    form(doc, suggestion, { suggestion = null; flash.show(L("Vorschlag übernommen")) }, { sheet = it }, { confirmDelete = true },
                        { scope.launch { createShareLink(ctx, sync.api, doc.id, flash::show) } }, { nav.push(Route.Editor(doc.id)) }, preview, toolbar = true)
                }
                ActionBar(
                    pinned = doc.offline == OfflineState.PINNED, online = sync.network.isOnline,
                    onPin = { sync.setPinned(doc.id, doc.offline != OfflineState.PINNED) },
                    onLink = { scope.launch { createShareLink(ctx, sync.api, doc.id, flash::show) } },
                    onShare = file?.let { f -> { shareFile(ctx, f, doc.title) } },
                    onPages = { nav.push(Route.Editor(doc.id)) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = pad.calculateBottomPadding() + 12.dp),
                )
            }
            FlashHost(flash)
        }
    }

    val ff = file
    if (fullscreen && ff != null) FullscreenPdf(ff, token, doc.title, { fullscreen = false }) { shareFile(ctx, ff, doc.title) }

    when (sheet) {
        DetailSheet.TAGS -> TagPickerSheet(L("Tags"), doc.tags.toSet(), onDismiss = { sheet = null }) { sync.setTags(doc.id, it.sorted()) }
        DetailSheet.CORRESPONDENT -> ChoiceSheet(L("Korrespondent"), library.correspondentItems, doc.correspondent, onDismiss = { sheet = null }) { sync.setCorrespondent(doc.id, it) }
        DetailSheet.TYPE -> ChoiceSheet(L("Dokumenttyp"), library.typeItems, doc.documentType, onDismiss = { sheet = null }) { sync.setType(doc.id, it) }
        DetailSheet.PATH -> ChoiceSheet(L("Speicherpfad"), library.pathItems, doc.storagePath, onDismiss = { sheet = null }) { sync.setStoragePath(doc.id, it) }
        null -> {}
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(L("Dokument löschen?")) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; sync.deleteDocument(id); nav.pop() }) { Text(L("In den Papierkorb"), color = Tok.red) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(L("Abbrechen")) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.form(
    doc: Doc,
    suggestion: ApiSuggestions?,
    onSuggestionApplied: () -> Unit,
    openSheet: (DetailSheet) -> Unit,
    onDelete: () -> Unit,
    onShareLink: () -> Unit,
    onEditPages: () -> Unit,
    preview: (@Composable (Modifier) -> Unit)?,
    toolbar: Boolean = false,
) {
    if (preview != null) item(key = "preview") {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(380.dp).clip(RoundedCornerShape(20.dp))) { preview(Modifier.fillMaxSize()) }
    }
    if (suggestion != null && suggestion.hasContent) item(key = "suggestion") { SuggestionSection(doc, suggestion, onSuggestionApplied) }

    section(L("Details"), key = "details") {
        val sync = LocalSession.current.sync
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            InlineField(doc.title, L("Titel"), align = androidx.compose.ui.text.style.TextAlign.Start, modifier = Modifier.fillMaxWidth()) { if (it.isNotBlank()) sync.setTitle(doc.id, it) }
        }
        RowDivider()
        DateRow(L("Erstellt"), doc.created) { sync.setCreated(doc.id, it) }
        RowDivider()
        ListRow(L("ASN"), trailing = { InlineField(doc.asn?.toString() ?: "", keyboard = KeyboardType.Number, modifier = Modifier.width(120.dp)) { sync.setAsn(doc.id, it.toIntOrNull()) } })
    }
    section(L("Zuordnung"), key = "assign") {
        val library = LocalSession.current.library
        ValueRow(L("Korrespondent"), library.correspondent(doc.correspondent)?.name ?: L("Keine")) { openSheet(DetailSheet.CORRESPONDENT) }
        RowDivider()
        ValueRow(L("Dokumenttyp"), library.type(doc.documentType)?.name ?: L("Keine")) { openSheet(DetailSheet.TYPE) }
        RowDivider()
        ValueRow(L("Speicherpfad"), library.path(doc.storagePath)?.name ?: L("Keine")) { openSheet(DetailSheet.PATH) }
        RowDivider()
        ListRow(L("Tags"), chevron = true, trailing = {
            if (doc.tags.isEmpty()) Text(L("Keine"), color = Tok.secondary)
            else FlowRow(Modifier.width(220.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                doc.tags.mapNotNull { library.tag(it) }.forEach { TagChip(it) }
            }
        }) { openSheet(DetailSheet.TAGS) }
    }
    section(L("Benutzerdefinierte Felder"), key = "fields") {
        val session = LocalSession.current
        val library = session.library
        doc.customFields.forEach { cf ->
            library.field(cf.field)?.let { f ->
                var menu by remember { mutableStateOf(false) }
                Box(Modifier.clickable { menu = true }) {
                    CustomFieldRow(f, cf.value) { session.sync.setCustomField(doc.id, f.id, it) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(L("Entfernen"), color = Tok.red) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Tok.red) },
                            onClick = { session.sync.setCustomField(doc.id, f.id, null); menu = false })
                    }
                }
                RowDivider()
            }
        }
        val missing = library.fields.filter { f -> doc.customFields.none { it.field == f.id } }
        if (missing.isNotEmpty()) {
            var menu by remember { mutableStateOf(false) }
            Box {
                ListRow(L("Feld hinzufügen"), titleColor = Tok.accent, leading = { Icon(Icons.Filled.Add, null, tint = Tok.accent) }) { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    missing.forEach { f ->
                        DropdownMenuItem(text = { Text(f.name) }, leadingIcon = { Icon(f.icon, null) }, onClick = { session.sync.setCustomField(doc.id, f.id, defaultValue(f)); menu = false })
                    }
                }
            }
        }
    }
    section(L("Notizen"), key = "notes") {
        val sync = LocalSession.current.sync
        doc.notes.forEach { n ->
            var menu by remember { mutableStateOf(false) }
            Box {
                Column(Modifier.fillMaxWidth().clickable { menu = true }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(n.text)
                    Text(listOfNotNull(n.user, n.created?.let { AppFormat.dateTime(it) }).joinToString(" · "), fontSize = 12.sp, color = Tok.secondary)
                }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(L("Löschen"), color = Tok.red) }, onClick = { sync.deleteNote(doc.id, n.id); menu = false })
                }
            }
            RowDivider()
        }
        var newNote by remember { mutableStateOf("") }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (newNote.isEmpty()) Text(L("Notiz hinzufügen…"), color = Tok.tertiary)
                BasicTextField(newNote, { newNote = it }, textStyle = TextStyle(color = Tok.label, fontSize = 16.sp), cursorBrush = SolidColor(Tok.accent), modifier = Modifier.fillMaxWidth())
            }
            IconButton(onClick = { sync.addNote(doc.id, newNote); newNote = "" }, enabled = newNote.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, null, tint = if (newNote.isNotBlank()) Tok.accent else Tok.tertiary)
            }
        }
    }
    section(L("Offline"), key = "offline") {
        val sync = LocalSession.current.sync
        val text = when (doc.offline) {
            OfflineState.PINNED -> L("Angeheftet · %d S.", doc.pageCount)
            OfflineState.CACHED -> L("Im Cache · wird bei Platzmangel entfernt")
            OfflineState.REMOTE -> L("Nur auf dem Server")
        }
        ListRow(L("Auf diesem Gerät halten"), text, trailing = { Switch(doc.offline == OfflineState.PINNED, { sync.setPinned(doc.id, it) }) }) { sync.setPinned(doc.id, doc.offline != OfflineState.PINNED) }
        if (doc.hasPendingChanges) {
            RowDivider()
            ListRow(L("Änderungen warten auf Abgleich"), titleColor = Tok.orange, leading = { Icon(Icons.Filled.Autorenew, null, tint = Tok.orange) })
        }
    }
    section(key = "actions") {
        val online = LocalSession.current.sync.network.isOnline
        if (!toolbar) {
            ListRow(L("Seiten bearbeiten"), leading = { Icon(Icons.Filled.ContentCopy, null, tint = Tok.accent) }, chevron = true, onClick = onEditPages)
            RowDivider()
            ListRow(L("Share-Link erstellen"), leading = { Icon(Icons.Filled.Link, null, tint = if (online) Tok.accent else Tok.tertiary) }, enabled = online, onClick = onShareLink)
            RowDivider()
        }
        ListRow(L("Löschen"), titleColor = Tok.red, leading = { Icon(Icons.Filled.Delete, null, tint = Tok.red) }, onClick = onDelete)
    }
}

/** Floating bar with the document actions. */
@Composable
private fun ActionBar(pinned: Boolean, online: Boolean, onPin: () -> Unit, onLink: () -> Unit, onShare: (() -> Unit)?, onPages: () -> Unit, modifier: Modifier) {
    androidx.compose.material3.Surface(modifier, shape = androidx.compose.foundation.shape.CircleShape,
        color = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer, shadowElevation = 6.dp) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = { onShare?.invoke() }, enabled = onShare != null) { Icon(Icons.Filled.Share, L("Teilen")) }
            IconButton(onClick = onLink, enabled = online) { Icon(Icons.Filled.Link, L("Share-Link erstellen")) }
            IconButton(onClick = onPin) { Icon(if (pinned) Icons.Filled.DownloadDone else Icons.Filled.DownloadForOffline, L("Auf diesem Gerät halten")) }
            Button(onClick = onPages) { Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp)); Text(" " + tr("Seiten", "Pages")) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionSection(doc: Doc, s: ApiSuggestions, onApplied: () -> Unit) {
    val session = LocalSession.current
    val library = session.library
    ch.rolfwalker.leafdoc.ui.Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, null, tint = Tok.accent, modifier = Modifier.size(18.dp)); Text(L("Vorschlag vom Server"), fontWeight = FontWeight.Bold)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                s.correspondents?.firstOrNull()?.let { library.correspondent(it) }?.let { Chip(it.name) }
                s.documentTypes?.firstOrNull()?.let { library.type(it) }?.let { Chip(it.name) }
                (s.tags ?: emptyList()).take(3).mapNotNull { library.tag(it) }.forEach { TagChip(it) }
            }
            Button(onClick = { applySuggestion(session, doc, s); onApplied() }) { Text(L("Übernehmen")) }
        }
    }
}

/** Applies server suggestions and removes the inbox tags. */
fun applySuggestion(session: ch.rolfwalker.leafdoc.app.Session, doc: Doc, s: ApiSuggestions) {
    val sync = session.sync
    val inbox = session.library.inboxTagIds
    s.correspondents?.firstOrNull()?.let { sync.setCorrespondent(doc.id, it) }
    s.documentTypes?.firstOrNull()?.let { sync.setType(doc.id, it) }
    val tags = doc.tags.filter { it !in inbox }.toMutableList()
    for (t in s.tags ?: emptyList()) if (t !in tags) tags += t
    sync.setTags(doc.id, tags)
}

private suspend fun createShareLink(ctx: Context, api: ch.rolfwalker.leafdoc.api.PaperlessApi, id: Int, flash: (String) -> Unit) {
    try {
        val url = api.createShareLink(id, System.currentTimeMillis() + 7 * 86_400_000L, archive = true)
        ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Leafdoc", url))
        flash(L("Link kopiert · 7 Tage gültig"))
    } catch (e: Exception) { flash(e.userText) }
}

/** Shares the PDF with other apps (ShareLink on iOS). */
fun shareFile(ctx: Context, f: File, title: String) {
    val out = File(ctx.cacheDir, "share").apply { mkdirs() }.let { File(it, title.replace(Regex("[/\\\\:*?\"<>|]"), "-").take(80) + ".pdf") }
    f.copyTo(out, overwrite = true)
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", out)
    val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, title))
}

/** PDF full screen (not possible on iOS): all pages, pinch zoom, double tap, close with back or ✕. */
@Composable
private fun FullscreenPdf(file: File, token: String, title: String, onClose: () -> Unit, onShare: () -> Unit) {
    androidx.compose.ui.window.Dialog(onClose, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ch.rolfwalker.leafdoc.ui.DialogSystemBars()
        Column(Modifier.fillMaxSize().background(Tok.background)) {
            Row(Modifier.fillMaxWidth().background(Tok.card).androidx_statusBars().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, tr("Schliessen", "Close")) }
                Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = onShare) { Icon(Icons.Filled.Share, L("Teilen")) }
            }
            PdfView(file, token, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

private fun Modifier.androidx_statusBars() = this.then(Modifier.statusBarsPadding())
