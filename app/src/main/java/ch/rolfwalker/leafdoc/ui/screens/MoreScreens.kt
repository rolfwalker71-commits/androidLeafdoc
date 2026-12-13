package ch.rolfwalker.leafdoc.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesomeMotion
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Delete as DeleteIcon
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.leafdoc.api.ApiDates
import ch.rolfwalker.leafdoc.api.ApiTask
import ch.rolfwalker.leafdoc.api.ApiTrashItem
import ch.rolfwalker.leafdoc.api.DemoApi
import ch.rolfwalker.leafdoc.api.MetadataKind
import ch.rolfwalker.leafdoc.api.userText
import ch.rolfwalker.leafdoc.app.Account
import ch.rolfwalker.leafdoc.app.AppModel
import ch.rolfwalker.leafdoc.core.AppFormat
import ch.rolfwalker.leafdoc.core.DateOrder
import ch.rolfwalker.leafdoc.core.Fmt
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.core.Lang
import ch.rolfwalker.leafdoc.core.TimeFormat
import ch.rolfwalker.leafdoc.core.tr
import ch.rolfwalker.leafdoc.store.Tag
import ch.rolfwalker.leafdoc.ui.EmptyState
import ch.rolfwalker.leafdoc.ui.Hue
import ch.rolfwalker.leafdoc.ui.HueRow
import ch.rolfwalker.leafdoc.ui.IconBadge
import ch.rolfwalker.leafdoc.ui.LibrarySource
import ch.rolfwalker.leafdoc.ui.ListRow
import ch.rolfwalker.leafdoc.ui.ListScreen
import ch.rolfwalker.leafdoc.ui.LocalNav
import ch.rolfwalker.leafdoc.ui.LocalSession
import ch.rolfwalker.leafdoc.ui.ManageKind
import ch.rolfwalker.leafdoc.ui.Route
import ch.rolfwalker.leafdoc.ui.RowDivider
import ch.rolfwalker.leafdoc.ui.Screen
import ch.rolfwalker.leafdoc.ui.Sheet
import ch.rolfwalker.leafdoc.ui.ToggleRow
import androidx.compose.material.icons.filled.Palette
import ch.rolfwalker.leafdoc.ui.STATIC_COLORS
import ch.rolfwalker.leafdoc.core.Prefs
import ch.rolfwalker.leafdoc.ui.Tok
import ch.rolfwalker.leafdoc.ui.ValueRow
import ch.rolfwalker.leafdoc.ui.section
import ch.rolfwalker.leafdoc.update.Updater
import kotlinx.coroutines.launch

// ---- Mehr ----------------------------------------------------------------------------------------------------------

@Composable
fun MoreScreen() {
    val session = LocalSession.current
    val library = session.library
    val sync = session.sync
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var showIntro by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { Updater.check() }

    ListScreen(L("Mehr")) {
        section {
            Row(Modifier.fillMaxWidth().clickable { nav.push(Route.Account) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(Icons.Filled.AccountCircle, null, tint = Tok.accent, modifier = Modifier.size(44.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (session.isDemo) L("Demo-Konto") else session.account.username, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(session.account.serverUrl, fontSize = 13.sp, color = Tok.secondary, maxLines = 1)
                }
            }
        }
        section { HueRow(Icons.Filled.Language, Hue.DASHBOARD, L("Sprache & Formate")) { nav.push(Route.Appearance) } }
        section(L("Ablage verwalten")) {
            ManageKind.entries.forEachIndexed { i, k ->
                if (i > 0) RowDivider(56.dp)
                val count = when (k) {
                    ManageKind.TAGS -> library.tags.size; ManageKind.CORRESPONDENTS -> library.correspondents.size; ManageKind.TYPES -> library.types.size
                    ManageKind.PATHS -> library.paths.size; ManageKind.FIELDS -> library.fields.size
                }
                HueRow(k.icon, k.hue, k.title, badge = count) { nav.push(Route.Manage(k)) }
            }
        }
        section(L("Offline & Sync")) {
            HueRow(Icons.Filled.Autorenew, Hue.OFFLINE, L("Speicher & Sync"), badge = sync.pendingCount) { nav.push(Route.OfflineSync) }
            RowDivider(56.dp)
            ToggleRow(L("Offline-Modus erzwingen"), sync.network.simulateOffline, leading = { IconBadge(Icons.Filled.WifiOff, Hue.WARNING) }) { sync.network.setSimulate(it) }
        }
        section(L("System")) {
            HueRow(Icons.Filled.Notifications, Hue.TASKS, L("Aufgaben")) { nav.push(Route.Tasks) }
            RowDivider(56.dp)
            HueRow(Icons.Filled.DeleteIcon, Hue.TRASH, L("Papierkorb")) { nav.push(Route.Trash) }
            RowDivider(56.dp)
            HueRow(Icons.Filled.AutoFixHigh, Hue.SHORTCUTS, L("Kurzbefehle & Links")) { nav.push(Route.Shortcuts) }
            RowDivider(56.dp)
            HueRow(Icons.Filled.AutoAwesomeMotion, Hue.DOCUMENTS, L("Einführung ansehen"), chevron = false) { showIntro = true }
        }
        // Android only: in-app update from GitHub releases (no Play Store)
        section(tr("App-Version", "App version"), footer = tr("Leafdoc für Android wird über GitHub verteilt. Neue Versionen lassen sich hier direkt installieren.",
            "Leafdoc for Android is distributed via GitHub. New versions can be installed right here.")) {
            when (val st = Updater.state) {
                is Updater.State.Available -> HueRow(Icons.Filled.SystemUpdate, Hue.DOCUMENTS, tr("Update installieren", "Install update"),
                    tr("Version %s verfügbar", "Version %s available").format(st.release.name)) {
                    if (!Updater.canInstall(ctx)) Updater.openInstallPermission(ctx) else scope.launch { Updater.downloadAndInstall(ctx, st.release) }
                }
                is Updater.State.Downloading -> Column(Modifier.padding(16.dp)) {
                    Text(tr("Lade Update…", "Downloading update…")); LinearProgressIndicator({ st.progress }, Modifier.fillMaxWidth().padding(top = 8.dp))
                }
                is Updater.State.Installing -> ListRow(tr("Installiere…", "Installing…"), trailing = { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) })
                is Updater.State.Failed -> HueRow(Icons.Filled.SystemUpdate, Hue.WARNING, tr("Erneut versuchen", "Try again"), st.message) { scope.launch { Updater.downloadAndInstall(ctx, st.release) } }
                else -> ListRow(Updater.currentVersion, tr("Aktuell", "Up to date"), leading = { IconBadge(Icons.Filled.CheckCircle, Hue.SECURITY) }) { scope.launch { Updater.check(force = true) } }
            }
        }
    }
    if (showIntro) androidx.compose.ui.window.Dialog({ showIntro = false }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        IntroView(finishTitle = L("Fertig")) { showIntro = false }
    }
}

// ---- Konto ---------------------------------------------------------------------------------------------------------

@Composable
fun AccountScreen() {
    val session = LocalSession.current
    val scope = rememberCoroutineScope()
    var confirmRemove by remember { mutableStateOf<Account?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    ListScreen(L("Konto")) {
        section(L("Aktives Konto")) {
            ValueRow(L("Server"), session.account.serverUrl); RowDivider()
            ValueRow(L("Benutzer"), session.account.username); RowDivider()
            ValueRow(L("API"), if (session.isDemo) L("Demo (lokal)") else "REST v9")
        }
        section(L("Konten"), footer = tr("Lange drücken zum Entfernen.", "Long press to remove.")) {
            AppModel.accounts.forEachIndexed { i, a ->
                if (i > 0) RowDivider()
                var menu by remember { mutableStateOf(false) }
                Box {
                    ListRow(if (a.isDemo) L("Demo") else a.name, a.serverUrl,
                        modifier = Modifier,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (a.id == session.account.id) Icon(Icons.Filled.Check, null, tint = Tok.accent)
                                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, null, tint = Tok.secondary) }
                            }
                        }) { AppModel.switchTo(a) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(L("Entfernen"), color = Tok.red) }, onClick = { confirmRemove = a; menu = false })
                    }
                }
            }
            RowDivider()
            HueRow(Icons.Filled.Add, Hue.DOCUMENTS, L("Server hinzufügen"), chevron = false) { showAdd = true }
        }
        section(L("Sicherheit")) {
            ToggleRow(L("Mit Face ID sperren"), AppModel.lockEnabled, leading = { IconBadge(Icons.Filled.Fingerprint, Hue.SECURITY) }) { AppModel.lockEnabled = it }
        }
        if (session.isDemo) section(L("Entwickler (Demo)"), footer = L("Ändert das erste Dokument auf dem Demo-Server. Bearbeite es vorher offline und gehe wieder online.")) {
            ListRow(L("Konflikt simulieren"), titleColor = Tok.accent) {
                val id = session.library.docs.firstOrNull()?.id ?: return@ListRow
                scope.launch { (session.api as? DemoApi)?.simulateRemoteEdit(id) }
            }
        }
    }
    confirmRemove?.let { a ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text(L("Konto entfernen?")) },
            confirmButton = { TextButton(onClick = { confirmRemove = null; AppModel.remove(a) }) { Text(L("Entfernen und lokale Daten löschen"), color = Tok.red) } },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text(L("Abbrechen")) } },
        )
    }
    if (showAdd) androidx.compose.ui.window.Dialog({ showAdd = false }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        OnboardingView(onClose = { showAdd = false })
    }
}

// ---- Ablage verwalten ----------------------------------------------------------------------------------------------

@Composable
fun ManageScreen(kind: ManageKind) {
    val session = LocalSession.current
    val library = session.library
    val sync = session.sync
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    fun delete(k: MetadataKind, id: Int) = scope.launch {
        try { sync.api.deleteMetadata(k, id); sync.sync(manual = true) } catch (e: Exception) { error = e.userText }
    }
    fun create() {
        val name = newName.trim(); newName = ""
        if (name.isEmpty()) return
        scope.launch {
            try {
                when (kind) {
                    ManageKind.TAGS -> sync.api.createTag(name, null, null)
                    ManageKind.CORRESPONDENTS -> sync.api.createCorrespondent(name)
                    ManageKind.TYPES -> sync.api.createDocumentType(name)
                    else -> {}
                }
                sync.sync(manual = true)
            } catch (e: Exception) { error = e.userText }
        }
    }

    ListScreen(kind.title, actions = {
        if (kind == ManageKind.TAGS || kind == ManageKind.CORRESPONDENTS || kind == ManageKind.TYPES)
            IconButton(onClick = { showNew = true }, enabled = sync.network.isOnline) { Icon(Icons.Filled.Add, L("Neu anlegen")) }
    }) {
        error?.let { e -> item { Text(e, color = Tok.red, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) } }
        section(footer = if (kind == ManageKind.CORRESPONDENTS || kind == ManageKind.TYPES) tr("Lange drücken zum Löschen.", "Long press to delete.") else null) {
            when (kind) {
                ManageKind.TAGS -> TagOutline(library.rootTags, 0)
                ManageKind.CORRESPONDENTS -> library.correspondents.forEachIndexed { i, c ->
                    if (i > 0) RowDivider()
                    DeletableRow(c.name, Fmt.number(c.documentCount), { nav.push(Route.Source(LibrarySource.CorrespondentSrc(c.id))) }) { delete(MetadataKind.CORRESPONDENT, c.id) }
                }
                ManageKind.TYPES -> library.types.forEachIndexed { i, t ->
                    if (i > 0) RowDivider()
                    DeletableRow(t.name, Fmt.number(t.documentCount), { nav.push(Route.Source(LibrarySource.TypeSrc(t.id))) }) { delete(MetadataKind.DOCUMENT_TYPE, t.id) }
                }
                ManageKind.PATHS -> library.paths.forEachIndexed { i, p -> if (i > 0) RowDivider(); ListRow(p.name, p.path) }
                ManageKind.FIELDS -> library.fields.forEachIndexed { i, f ->
                    if (i > 0) RowDivider(52.dp)
                    ListRow(f.name, f.dataType, leading = { Icon(f.icon, null, tint = Tok.secondary) })
                }
            }
        }
    }
    if (showNew) AlertDialog(
        onDismissRequest = { showNew = false; newName = "" },
        title = { Text(L("Neu anlegen")) },
        text = { OutlinedTextField(newName, { newName = it }, label = { Text(L("Name")) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { showNew = false; create() }) { Text(L("Anlegen")) } },
        dismissButton = { TextButton(onClick = { showNew = false; newName = "" }) { Text(L("Abbrechen")) } },
    )
}

@Composable
private fun DeletableRow(title: String, value: String, onOpen: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().combinedClick(onOpen) { menu = true }.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(title, modifier = Modifier.weight(1f)); Text(value, color = Tok.secondary)
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text(L("Löschen"), color = Tok.red) }, onClick = { menu = false; onDelete() })
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.combinedClick(onClick: () -> Unit, onLong: () -> Unit) = this.combinedClickable(onClick = onClick, onLongClick = onLong)

@Composable
private fun TagOutline(tags: List<Tag>, depth: Int) {
    val library = LocalSession.current.library
    val nav = LocalNav.current
    tags.forEachIndexed { i, t ->
        if (i > 0 || depth > 0) RowDivider()
        val kids = library.children(t.id)
        var open by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().clickable { nav.push(Route.Source(LibrarySource.TagSrc(t.id))) }.padding(start = 16.dp + 20.dp * depth, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(t.color))
            Text(t.name, modifier = Modifier.weight(1f))
            if (t.isInbox) Text(L("Inbox"), fontSize = 11.sp, modifier = Modifier.clip(CircleShape).background(Tok.fill).padding(horizontal = 6.dp, vertical = 2.dp))
            Text(Fmt.number(t.documentCount), color = Tok.secondary)
            if (kids.isNotEmpty()) IconButton(onClick = { open = !open }) { Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = Tok.secondary) }
            else Box(Modifier.size(48.dp))
        }
        if (open) TagOutline(kids, depth + 1)
    }
}

// ---- Sprache & Formate ---------------------------------------------------------------------------------------------

@Composable
fun AppearanceScreen() {
    val ctx = LocalContext.current
    ListScreen(L("Sprache & Formate")) {
        if (Build.VERSION.SDK_INT >= 31) section(tr("Farben", "Colors")) {
            ToggleRow(tr("Farben vom Hintergrundbild", "Colors from wallpaper"), !Prefs.bool(STATIC_COLORS), tr("Aus: Leafdoc-Grün", "Off: Leafdoc green"),
                leading = { IconBadge(Icons.Filled.Palette, Hue.DOCUMENTS) }) { Prefs.set(STATIC_COLORS, !it) }
        }
        section(footer = L("Die Sprache stellst du in den iOS-Einstellungen unter Leafdoc ein. Leafdoc gibt es auf Deutsch und Englisch.")) {
            ListRow(L("Sprache"), leading = { IconBadge(Icons.Filled.Translate, Hue.SHORTCUTS) }, trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(Lang.locale.getDisplayLanguage(Lang.locale).replaceFirstChar { it.titlecase(Lang.locale) }, color = Tok.secondary)
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = Tok.tertiary, modifier = Modifier.size(16.dp))
                }
            }) {
                val intent = if (Build.VERSION.SDK_INT >= 33) Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                else Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                runCatching { ctx.startActivity(intent) }
            }
        }
        section(L("Datum & Uhrzeit"), footer = L("Beispiel: %s. Das Format gilt in Listen, Details und Auswahlfeldern der App.", AppFormat.example(AppFormat.dateOrder, AppFormat.timeFormat))) {
            PickerRow(L("Datum"), Icons.Filled.CalendarToday, Hue.RECENT,
                listOf(DateOrder.SYSTEM to L("Wie das Gerät"), DateOrder.DMY to L("Tag.Monat.Jahr (31.12.2026)"), DateOrder.MDY to L("Monat/Tag/Jahr (12/31/2026)"), DateOrder.YMD to L("Jahr-Monat-Tag (2026-12-31)")),
                AppFormat.dateOrder) { AppFormat.setDateOrder(it) }
            RowDivider(56.dp)
            PickerRow(L("Uhrzeit"), Icons.Filled.Schedule, Hue.FAVORITES,
                listOf(TimeFormat.SYSTEM to L("Wie das Gerät"), TimeFormat.H24 to L("24 Stunden (14:30)"), TimeFormat.H12 to L("12 Stunden (2:30 PM)")),
                AppFormat.timeFormat) { AppFormat.setTimeFormat(it) }
        }
    }
}

/** Row with a dropdown of options (Picker on iOS). */
@Composable
fun <T> PickerRow(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, hue: Hue?, options: List<Pair<T, String>>, value: T, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ListRow(title, leading = if (icon != null && hue != null) ({ IconBadge(icon, hue) }) else null,
            trailing = { Text(options.firstOrNull { it.first == value }?.second ?: "", color = Tok.secondary, maxLines = 1) }) { open = true }
        DropdownMenu(open, { open = false }) {
            options.forEach { (v, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { onPick(v); open = false }, trailingIcon = { if (v == value) Icon(Icons.Filled.Check, null, tint = Tok.accent) })
            }
        }
    }
}

// ---- Kurzbefehle & Links -------------------------------------------------------------------------------------------

@Composable
fun ShortcutsScreen() {
    val ctx = LocalContext.current
    val examples = listOf(
        L("Dokument öffnen (Nummer anpassen)") to "leafdoc://document/123", L("Inbox") to "leafdoc://inbox", L("Suche") to "leafdoc://search?q=Police",
        L("Scanner") to "leafdoc://scan", L("Dashboard") to "leafdoc://dashboard",
    )
    ListScreen(L("Kurzbefehle & Links")) {
        item { Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) { Illustration(IllustrationKind.SHORTCUTS, 180.dp) } }
        section(L("Siri & Kurzbefehle")) {
            Text(L("Leafdoc bietet Aktionen für Siri und die Kurzbefehle-App: Dokumente suchen, die Inbox öffnen, scannen und Dateien hochladen. Das Ergebnis der Suche lässt sich weiterverwenden, zum Beispiel um eine Webadresse oder einen Dienst wie n8n oder Home Assistant anzustoßen."),
                fontSize = 15.sp, modifier = Modifier.padding(16.dp))
        }
        section(L("Links"), footer = L("Mit diesen Links öffnest du Leafdoc gezielt, etwa aus einer Benachrichtigung von ntfy oder Pushover, aus einer Notiz oder einem Kurzbefehl. Die Nummer eines Dokuments zeigt Paperless-ngx in seiner Adresse.")) {
            examples.forEachIndexed { i, (title, link) ->
                if (i > 0) RowDivider()
                Column(Modifier.fillMaxWidth().clickable {
                    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Leafdoc", link))
                }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(title, fontSize = 15.sp)
                    Text(link, fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = Tok.secondary)
                }
            }
        }
    }
}

// ---- Aufgaben, Papierkorb ------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen() {
    val session = LocalSession.current
    val sync = session.sync
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var tasks by remember { mutableStateOf<List<ApiTask>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun load() {
        if (!sync.network.isOnline) { error = L("Offline"); return }
        loading = true
        try { tasks = sync.api.tasks(); error = null } catch (e: Exception) { error = e.userText }
        loading = false
    }
    LaunchedEffect(Unit) { load() }

    Screen(L("Aufgaben")) { pad ->
        PullToRefreshBox(loading, { scope.launch { load() } }, Modifier.padding(top = pad.calculateTopPadding())) {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth()) {
                error?.let { e -> item { ListRow(e, leading = { Icon(Icons.Filled.WifiOff, null, tint = Tok.secondary) }) } }
                if (tasks.isEmpty() && !loading) item {
                    EmptyState(Icons.Filled.NotificationsOff, L("Keine Aufgaben"), if (sync.network.isOnline) L("Aktuell wird nichts verarbeitet.") else L("Aufgaben gibt es nur online."))
                }
                if (tasks.isNotEmpty()) section {
                    tasks.forEachIndexed { i, t ->
                        if (i > 0) RowDivider(52.dp)
                        val docId = t.relatedDocument?.toIntOrNull()?.takeIf { session.library.doc(it) != null }
                        ListRow(t.taskFileName ?: L("Aufgabe"), statusText(t), leading = {
                            when (t.status) {
                                "SUCCESS" -> Icon(Icons.Filled.CheckCircle, null, tint = Tok.green)
                                "FAILURE" -> Icon(Icons.Filled.Cancel, null, tint = Tok.red)
                                else -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            }
                        }, chevron = docId != null, onClick = docId?.let { id -> { nav.push(Route.Doc(id)) } })
                    }
                }
            }
        }
    }
}

private fun statusText(t: ApiTask): String = when (t.status) {
    "SUCCESS" -> L("Fertig") + (ApiDates.parse(t.dateDone)?.let { " · " + AppFormat.time(it) } ?: "")
    "FAILURE" -> t.result ?: L("Fehlgeschlagen")
    "STARTED" -> L("Wird verarbeitet…")
    else -> L("In Warteschlange")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen() {
    val sync = LocalSession.current.sync
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<ApiTrashItem>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    suspend fun load() {
        if (!sync.network.isOnline) { error = L("Offline"); return }
        loading = true
        try { items = sync.api.trash(); error = null } catch (e: Exception) { error = e.userText }
        loading = false
    }
    fun act(action: String, ids: List<Int>) {
        if (!sync.network.isOnline) { error = L("Offline"); return }
        scope.launch {
            try { sync.api.trashAction(action, ids); load(); if (action == "restore") sync.sync(manual = true) } catch (e: Exception) { error = e.userText }
        }
    }
    LaunchedEffect(Unit) { load() }

    Screen(L("Papierkorb"), actions = {
        if (items.isNotEmpty()) Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, null) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text(L("Alle wiederherstellen")) }, onClick = { menu = false; act("restore", items.map { it.id }) })
                DropdownMenuItem(text = { Text(L("Papierkorb leeren"), color = Tok.red) }, onClick = { menu = false; act("empty", items.map { it.id }) })
            }
        }
    }) { pad ->
        PullToRefreshBox(loading, { scope.launch { load() } }, Modifier.padding(top = pad.calculateTopPadding())) {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth()) {
                error?.let { e -> item { ListRow(e, leading = { Icon(Icons.Filled.WifiOff, null, tint = Tok.secondary) }) } }
                if (items.isEmpty() && !loading) item { EmptyState(Icons.Filled.Delete, L("Papierkorb ist leer"), if (error == null) "" else L("Der Papierkorb ist nur online abrufbar.")) }
                if (items.isNotEmpty()) section(footer = tr("Wiederherstellen oder endgültig löschen über die Knöpfe rechts.", "Restore or delete permanently with the buttons on the right.")) {
                    items.forEachIndexed { i, it ->
                        if (i > 0) RowDivider()
                        ListRow(it.title, L("Gelöscht %s", ApiDates.parse(it.deletedAt)?.let { d -> Fmt.relative(d) } ?: ""), trailing = {
                            Row {
                                TextButton(onClick = { act("restore", listOf(it.id)) }) { Text(L("Wiederherstellen"), color = Tok.green) }
                                IconButton(onClick = { act("empty", listOf(it.id)) }) { Icon(Icons.Filled.Delete, L("Löschen"), tint = Tok.red) }
                            }
                        })
                    }
                }
            }
        }
    }
}

