package ch.rolfwalker.leafdoc.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.leafdoc.api.ApiDates
import ch.rolfwalker.leafdoc.api.intArray
import ch.rolfwalker.leafdoc.api.intValue
import ch.rolfwalker.leafdoc.api.stringValue
import ch.rolfwalker.leafdoc.core.AppFormat
import ch.rolfwalker.leafdoc.core.Fmt
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.sync.ConflictResolution
import ch.rolfwalker.leafdoc.sync.InboxNotifier
import ch.rolfwalker.leafdoc.sync.OutboxItem
import ch.rolfwalker.leafdoc.sync.OutboxPayload
import ch.rolfwalker.leafdoc.sync.OutboxStatus
import ch.rolfwalker.leafdoc.ui.HueRow
import ch.rolfwalker.leafdoc.ui.Hue
import ch.rolfwalker.leafdoc.ui.IconBadge
import ch.rolfwalker.leafdoc.ui.ListRow
import ch.rolfwalker.leafdoc.ui.ListScreen
import ch.rolfwalker.leafdoc.ui.LocalSession
import ch.rolfwalker.leafdoc.ui.RowDivider
import ch.rolfwalker.leafdoc.ui.Sheet
import ch.rolfwalker.leafdoc.ui.ToggleRow
import ch.rolfwalker.leafdoc.ui.Tok
import ch.rolfwalker.leafdoc.ui.ValueRow
import ch.rolfwalker.leafdoc.ui.section
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement

@Composable
fun OfflineSyncScreen(embedded: Boolean = false) {
    if (embedded) LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) { offlineSyncContent() }
    else ListScreen(L("Offline & Sync")) { offlineSyncContent() }
}

private fun LazyListScope.offlineSyncContent() {
    item { StatusSection() }
    item { StorageSection() }
    item { RulesSection() }
    item { NotifySection() }
    item { QueueSection() }
    section(L("Wie der Abgleich funktioniert")) {
        listOf(
            "Delta" to "Nur Dokumente, die seit dem letzten Sync geändert wurden.",
            "Löschungen" to "Die ID-Liste des Servers wird mit dem lokalen Bestand verglichen.",
            "Konflikte" to "Wurde ein Dokument inzwischen auf dem Server geändert, entscheidest du.",
            "Uploads" to "Scans und Dateien werden gesammelt und bei Verbindung hochgeladen.",
        ).forEachIndexed { i, (t, s) ->
            if (i > 0) RowDivider()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { Text(L(t), fontWeight = FontWeight.SemiBold, fontSize = 15.sp); Text(L(s), fontSize = 13.sp, color = Tok.secondary) }
        }
    }
}

@Composable
private fun StatusSection() {
    val sync = LocalSession.current.sync
    val scope = rememberCoroutineScope()
    ch.rolfwalker.leafdoc.ui.Section(footer = L("Die App verhält sich, als gäbe es keine Verbindung: Änderungen werden nur gesammelt, nichts wird gesendet. Ohne diesen Schalter erkennt die App fehlendes Netz selbst. Nützlich zum Daten sparen und zum Ausprobieren.")) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (sync.network.isOnline) L("Verbunden") else L("Offline"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(sync.lastSync?.let { L("Letzter Abgleich %s", Fmt.relative(it)) } ?: L("Noch nicht synchronisiert"), fontSize = 13.sp, color = Tok.secondary)
                if (sync.lastSummary.isNotEmpty()) Text(sync.lastSummary, fontSize = 12.sp, color = Tok.secondary)
            }
            if (sync.isSyncing) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            else OutlinedButton(onClick = { scope.launch { sync.sync(manual = true) } }, enabled = sync.network.isOnline) {
                Icon(Icons.Filled.Autorenew, null, Modifier.size(16.dp)); Text(" " + L("Jetzt"))
            }
        }
        if (sync.isSyncing) Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Text(sync.statusText, fontSize = 13.sp, color = Tok.secondary)
            sync.progress?.let { p -> LinearProgressIndicator({ p }, Modifier.fillMaxWidth().padding(vertical = 6.dp)) }
        }
        sync.lastError?.let { e ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Warning, null, tint = Tok.orange, modifier = Modifier.size(16.dp)); Text(e, fontSize = 13.sp, color = Tok.orange)
            }
        }
        RowDivider()
        ToggleRow(L("Offline-Modus erzwingen"), sync.network.simulateOffline, leading = { IconBadge(Icons.Filled.WifiOff, Hue.WARNING) }) { sync.network.setSimulate(it) }
    }
}

@Composable
private fun StorageSection() {
    val session = LocalSession.current
    val sync = session.sync
    val library = session.library
    sync.fileRevision
    var cleared by remember { mutableStateOf(0) }
    cleared
    val files = sync.files.bytes("files"); val thumbs = sync.files.bytes("thumbs"); val staging = sync.files.bytes("staging")
    val limit = sync.settings.maxCacheMB.toLong() * 1_000_000
    val pinned = library.docs.count { it.offline == ch.rolfwalker.leafdoc.store.OfflineState.PINNED }
    ch.rolfwalker.leafdoc.ui.Section(L("Speicher auf diesem Gerät")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(ch.rolfwalker.leafdoc.R.drawable.ill_offline), null,
                Modifier.size(110.dp).align(Alignment.CenterHorizontally))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(Fmt.bytes(files + thumbs + staging), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(L("von %s Limit", Fmt.bytes(limit)), fontSize = 13.sp, color = Tok.secondary, modifier = Modifier.padding(bottom = 3.dp))
            }
            val accent = Tok.accent; val teal = Tok.teal; val orange = Tok.orange
            Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Tok.fill), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                listOf(files to accent, thumbs to teal, staging to orange).forEach { (v, c) ->
                    val frac = (v.toFloat() / limit.coerceAtLeast(1)).coerceIn(0f, 1f)
                    if (v > 0) Box(Modifier.fillMaxWidth(frac.coerceAtLeast(0.01f)).height(10.dp).background(c))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Legend(L("PDFs %s", Fmt.bytes(files)), accent); Legend(L("Vorschau %s", Fmt.bytes(thumbs)), teal)
                if (staging > 0) Legend(L("Uploads %s", Fmt.bytes(staging)), orange)
            }
            Text(L("%d Dokumente angeheftet · %d mit Metadaten lokal", pinned, library.docs.size), fontSize = 13.sp, color = Tok.secondary)
            TextButton(onClick = { sync.files.clearThumbs(); cleared++ }, contentPadding = PaddingValues(0.dp)) { Text(L("Vorschaubilder leeren"), fontSize = 13.sp) }
        }
    }
}

@Composable
private fun Legend(text: String, c: Color) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(c)); Text(text, fontSize = 12.sp, color = Tok.secondary)
}

@Composable
private fun RulesSection() {
    val session = LocalSession.current
    val sync = session.sync
    val library = session.library
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = sync.settings
    var showTags by remember { mutableStateOf(false) }
    val footer = if (!s.pinAll) L("Metadaten, Tags und Volltext aller Dokumente liegen immer lokal vor. Die PDF-Dateien werden nach diesen Regeln geladen.") else {
        val cached = maxOf(sync.offlineCount, 1)
        val estimate = sync.files.bytes("files") / cached * library.docs.size
        val free = Fmt.freeSpace(ctx)
        var t = L("Geschätzter Platzbedarf: %s. Das Cache-Limit gilt nicht. Die Dateien werden im Hintergrund geladen, auch Vorschaubilder.", Fmt.bytes(estimate))
        t += " " + L("Frei auf dem Gerät: %s.", Fmt.bytes(free))
        if (estimate > free * 9 / 10) t += " " + L("Das ist mehr als der freie Speicher.")
        t
    }
    ch.rolfwalker.leafdoc.ui.Section(L("Automatisch offline halten"), footer) {
        ToggleRow(L("Alle Dokumente offline halten"), s.pinAll, leading = { IconBadge(Icons.Filled.DownloadForOffline, Hue.OFFLINE) }) { on ->
            sync.updateSettings { it.copy(pinAll = on) }
            sync.reload()
            if (on) scope.launch { sync.reload().join(); sync.refreshOfflineFiles() }
        }
        val p = sync.offlineProgress
        if (p != null) Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            LinearProgressIndicator({ p.first.toFloat() / maxOf(p.second, 1) }, Modifier.fillMaxWidth())
            Text(L("Lade Dokumente %d von %d", p.first, p.second), fontSize = 12.sp, color = Tok.secondary)
        } else Text(L("%d von %d Dokumenten offline", sync.offlineCount, library.docs.size), fontSize = 13.sp, color = Tok.secondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        val enabled = !s.pinAll
        RowDivider()
        ToggleRow(L("Inbox"), s.pinInbox, enabled = enabled, leading = { IconBadge(Icons.Filled.Inbox, Hue.INBOX) }) { on -> sync.updateSettings { it.copy(pinInbox = on) }; applyRules(sync, scope) }
        RowDivider()
        ToggleRow(L("Favoriten"), s.pinFavorites, enabled = enabled, leading = { IconBadge(Icons.Filled.Star, Hue.FAVORITES) }) { on -> sync.updateSettings { it.copy(pinFavorites = on) }; applyRules(sync, scope) }
        RowDivider()
        PickerRow(L("Zuletzt hinzugefügt"), null, null, listOf(0 to L("Aus"), 30 to L("30 Tage"), 90 to L("90 Tage"), 365 to L("1 Jahr")), s.recentDays) { v ->
            sync.updateSettings { it.copy(recentDays = v) }; applyRules(sync, scope)
        }
        RowDivider()
        ValueRow(L("Tags"), if (s.pinTagIds.isEmpty()) L("Keine") else s.pinTagIds.mapNotNull { library.tag(it)?.name }.joinToString(", ")) { if (enabled) showTags = true }
        RowDivider()
        PickerRow(L("Cache-Limit"), null, null, listOf(500 to "500 MB", 2000 to "2 GB", 5000 to "5 GB", 10000 to "10 GB"), s.maxCacheMB) { v -> sync.updateSettings { it.copy(maxCacheMB = v) } }
        RowDivider()
        ToggleRow(L("Beim Öffnen synchronisieren"), s.syncOnForeground, leading = { IconBadge(Icons.Filled.Autorenew, Hue.OFFLINE) }) { on -> sync.updateSettings { it.copy(syncOnForeground = on) } }
    }
    if (showTags) TagPickerSheet(L("Tags offline halten"), s.pinTagIds.toSet(), live = true, onDismiss = { showTags = false }) { ids ->
        sync.updateSettings { it.copy(pinTagIds = ids.toList()) }; applyRules(sync, scope)
    }
}

private fun applyRules(sync: ch.rolfwalker.leafdoc.sync.SyncEngine, scope: kotlinx.coroutines.CoroutineScope) {
    scope.launch { sync.reload().join(); sync.refreshOfflineFiles() }
}

@Composable
private fun NotifySection() {
    val session = LocalSession.current
    val sync = session.sync
    val ctx = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    fun enable() {
        denied = false
        InboxNotifier.markKnown(session.library.inboxDocs, session.account.id)
        sync.updateSettings { it.copy(notifyInbox = true) }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) enable() else denied = true }
    ch.rolfwalker.leafdoc.ui.Section(L("Benachrichtigungen"), footer = if (denied) L("Benachrichtigungen sind für Leafdoc ausgeschaltet. Erlaube sie in den iOS-Einstellungen.")
        else L("Leafdoc meldet neue Dokumente in der Inbox, sobald iOS ihm im Hintergrund Zeit zum Abgleichen gibt. Das geschieht einige Male pro Stunde bis einige Male am Tag und nicht sofort. Es gibt keinen Push-Server, die Meldung entsteht auf deinem Gerät.")) {
        ToggleRow(L("Neue Dokumente melden"), sync.settings.notifyInbox, leading = { IconBadge(Icons.Filled.NotificationsActive, Hue.TASKS) }) { on ->
            if (!on) { sync.updateSettings { it.copy(notifyInbox = false) }; return@ToggleRow }
            if (Build.VERSION.SDK_INT >= 33 && !InboxNotifier.isAuthorized(ctx)) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else if (!InboxNotifier.isAuthorized(ctx)) denied = true
            else enable()
        }
    }
}

@Composable
private fun QueueSection() {
    val sync = LocalSession.current.sync
    ch.rolfwalker.leafdoc.ui.Section(L("Sync-Warteschlange (%d)", sync.outbox.size)) {
        if (sync.outbox.isEmpty()) ListRow(L("Nichts zu senden"), titleColor = Tok.secondary, leading = { Icon(Icons.Filled.CheckCircle, null, tint = Tok.secondary) })
        sync.outbox.forEachIndexed { i, item -> if (i > 0) RowDivider(52.dp); OutboxRow(item) }
    }
}

@Composable
private fun OutboxRow(item: OutboxItem) {
    val session = LocalSession.current
    val sync = session.sync
    var showConflict by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val color = when (item.status) { OutboxStatus.CONFLICT -> Tok.orange; OutboxStatus.FAILED -> Tok.red; else -> Tok.accent }
    val subtitle = listOfNotNull(item.docId?.let { session.library.doc(it)?.title }, AppFormat.time(item.createdAt)).joinToString(" · ")
    Box {
        Column(Modifier.fillMaxWidth().let { m -> m }) {
            ListRow(item.summary, subtitle, leading = { Icon(item.icon, null, tint = color, modifier = Modifier.width(26.dp)) }, trailing = {
                when (item.status) {
                    OutboxStatus.PENDING -> Icon(Icons.Filled.AccessTime, null, tint = Tok.secondary)
                    OutboxStatus.FAILED -> OutlinedButton(onClick = { sync.retry(item) }) { Text(L("Erneut")) }
                    OutboxStatus.CONFLICT -> Button(onClick = { showConflict = true }, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Tok.orange)) { Text(L("Lösen")) }
                }
            }) { menu = true }
            item.errorText?.let { Text(it, fontSize = 12.sp, color = if (item.status == OutboxStatus.CONFLICT) Tok.orange else Tok.red, modifier = Modifier.padding(start = 54.dp, end = 16.dp, bottom = 8.dp)) }
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text(L("Verwerfen"), color = Tok.red) }, onClick = { menu = false; sync.discard(item) })
        }
    }
    if (showConflict) ConflictSheet(item) { showConflict = false }
}

@Composable
fun ConflictSheet(item: OutboxItem, onDismiss: () -> Unit) {
    val session = LocalSession.current
    val library = session.library
    val sync = session.sync
    Sheet(L("Konflikt lösen"), onDismiss, cancel = L("Später")) {
        androidx.compose.foundation.rememberScrollState().let { st ->
            Column(Modifier.fillMaxWidth().verticalScroll(st).padding(bottom = 24.dp)) {
                Text(L("Das Dokument wurde auf dem Server geändert, während es offline bearbeitet wurde. Welche Version soll gelten?"), fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                val p = item.payload
                val mine = (p as? OutboxPayload.Patch)?.let { library.doc(it.docId) }
                if (p is OutboxPayload.Patch && mine != null) {
                    ch.rolfwalker.leafdoc.ui.Section(L("Deine Änderung (dieses Gerät)")) {
                        p.fields.keys.sorted().forEachIndexed { i, k -> if (i > 0) RowDivider(); ValueRow(label(k), describe(library, k, p.fields[k])) }
                    }
                    item.serverSnapshot?.let { s ->
                        ch.rolfwalker.leafdoc.ui.Section(L("Server (%s)", ApiDates.parse(s.modified)?.let { AppFormat.dateTime(it) } ?: L("neu"))) {
                            ValueRow(L("Titel"), s.title); RowDivider()
                            ValueRow(L("Tags"), s.tags.mapNotNull { library.tag(it)?.name }.joinToString(", ")); RowDivider()
                            ValueRow(L("Korrespondent"), library.correspondent(s.correspondent)?.name ?: "—")
                        }
                    }
                    ch.rolfwalker.leafdoc.ui.Section(L("Lokal gespeichert")) { Text(mine.title, fontSize = 13.sp, color = Tok.secondary, modifier = Modifier.padding(16.dp)) }
                }
                ch.rolfwalker.leafdoc.ui.Section {
                    HueRow(Icons.Filled.PhoneAndroid, Hue.DOCUMENTS, L("Meine Änderung behalten"), chevron = false) { sync.resolve(item, ConflictResolution.KEEP_MINE); onDismiss() }
                    RowDivider(56.dp)
                    HueRow(Icons.Filled.Dns, Hue.ACCOUNT, L("Serverstand übernehmen"), chevron = false) { sync.resolve(item, ConflictResolution.USE_SERVER); onDismiss() }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}


private fun label(k: String) = when (k) {
    "title" -> L("Titel"); "tags" -> L("Tags"); "correspondent" -> L("Korrespondent"); "document_type" -> L("Typ"); "storage_path" -> L("Pfad")
    "created" -> L("Datum"); "custom_fields" -> L("Felder"); "archive_serial_number" -> L("ASN"); else -> k
}

private fun describe(library: ch.rolfwalker.leafdoc.store.LibraryStore, k: String, v: JsonElement?): String {
    v ?: return "—"
    return when (k) {
        "tags" -> (v.intArray ?: emptyList()).mapNotNull { library.tag(it)?.name }.joinToString(", ")
        "correspondent" -> v.intValue?.let { library.correspondent(it)?.name } ?: L("Keiner")
        "document_type" -> v.intValue?.let { library.type(it)?.name } ?: L("Keiner")
        "custom_fields" -> L("geändert")
        else -> v.stringValue ?: "—"
    }
}
