package ch.rolfwalker.leafdoc.share

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import ch.rolfwalker.leafdoc.LeafdocApp
import ch.rolfwalker.leafdoc.api.UploadMetadata
import ch.rolfwalker.leafdoc.api.userText
import ch.rolfwalker.leafdoc.app.AppModel
import ch.rolfwalker.leafdoc.core.Fmt
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.core.Lang
import ch.rolfwalker.leafdoc.store.PdfTools
import ch.rolfwalker.leafdoc.sync.upload
import ch.rolfwalker.leafdoc.ui.LeafdocTheme
import ch.rolfwalker.leafdoc.ui.Tok
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** A file that should be uploaded */
data class SharedFile(val file: File, val fileName: String, val isImage: Boolean, val size: Long)

/**
 * «Teilen» → Leafdoc (port of the iOS share extension): PDFs, images and other documents from any app.
 * Several images can be combined into one PDF. Online the files are uploaded right away, otherwise they wait in the
 * queue of the app and are sent at the next connection.
 */
class ShareActivity : ComponentActivity() {
    private sealed class Phase {
        data object Loading : Phase()
        data object Ready : Phase()
        data object Sending : Phase()
        data object Sent : Phase()
        data object Queued : Phase()
        data class Failed(val text: String) : Phase()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LeafdocApp.ensureInit(this)
        Lang.update(this)
        val uris = incomingUris(intent)
        setContent { LeafdocTheme { ShareView(uris) } }
    }

    private fun incomingUris(i: Intent?): List<Uri> {
        i ?: return emptyList()
        return when (i.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java) ?: i.data)
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java) ?: emptyList()
            Intent.ACTION_VIEW -> listOfNotNull(i.data)
            else -> emptyList()
        }
    }

    private fun load(uris: List<Uri>): List<SharedFile> {
        val dir = File(cacheDir, "share-${System.nanoTime()}").apply { mkdirs() }
        return uris.mapNotNull { uri ->
            runCatching {
                var name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                    ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Dokument"
                val mime = contentResolver.getType(uri) ?: ""
                if (!name.contains('.')) name += when { mime == "application/pdf" -> ".pdf"; mime.startsWith("image/") -> "." + mime.substringAfter('/').replace("jpeg", "jpg"); else -> "" }
                val f = File(dir, name.replace("/", "-"))
                contentResolver.openInputStream(uri)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
                SharedFile(f, name, mime.startsWith("image/") || name.substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png", "heic", "heif", "webp"), f.length())
            }.getOrNull()
        }
    }

    @Composable
    private fun ShareView(uris: List<Uri>) {
        val scope = rememberCoroutineScope()
        var phase by remember { mutableStateOf<Phase>(Phase.Loading) }
        var files by remember { mutableStateOf<List<SharedFile>>(emptyList()) }
        var title by remember { mutableStateOf("") }
        var mergeImages by remember { mutableStateOf(true) }
        val session = AppModel.session
        val images = files.filter { it.isImage }
        val canMerge = images.size >= 2
        val resultCount = if (canMerge && mergeImages) files.size - images.size + 1 else files.size
        val online = session != null && !session.isDemo && session.sync.network.isOnline

        LaunchedEffect(Unit) {
            files = withContext(Dispatchers.IO) { load(uris) }
            phase = if (files.isEmpty()) Phase.Failed(L("Leafdoc kann diese Inhalte nicht aufnehmen. Unterstützt werden PDF, Bilder und Dokumente.")) else Phase.Ready
        }
        LaunchedEffect(phase) { if (phase == Phase.Sent || phase == Phase.Queued) { delay(1400); finish() } }

        /** Ready-to-send jobs: file, name, title. HEIC etc. become JPEG (Paperless can't read HEIC); images may be merged into a PDF. */
        suspend fun jobs(): List<Triple<File, String, String?>> = withContext(Dispatchers.Default) {
            val single = resultCount == 1
            val t = title.trim().takeIf { single && it.isNotEmpty() }
            val out = mutableListOf<Triple<File, String, String?>>()
            val merge = canMerge && mergeImages
            if (merge) {
                val bmps = images.mapNotNull { PdfTools.loadImage(it.file, 2200) }
                if (bmps.isNotEmpty()) {
                    val pdf = File(images.first().file.parentFile, "merged.pdf").apply { writeBytes(PdfTools.imagesToPdf(bmps)) }
                    out += Triple(pdf, "Scan ${LocalDate.now()}.pdf", t)
                }
            }
            for (f in files) {
                if (merge && f.isImage) continue
                if (f.isImage && f.fileName.substringAfterLast('.').lowercase() !in setOf("jpg", "jpeg", "png")) {
                    val bmp = PdfTools.loadImage(f.file, 4000) ?: continue
                    val jpg = File(f.file.parentFile, f.fileName.substringBeforeLast('.') + ".jpg").apply { writeBytes(PdfTools.jpeg(bmp)) }
                    out += Triple(jpg, jpg.name, t)
                } else out += Triple(f.file, f.fileName, t)
            }
            out
        }

        fun queue(list: List<Triple<File, String, String?>>) {
            val s = AppModel.session ?: return
            // Queue without sending right away: put into the outbox of the account
            list.forEach { (f, name, t) -> s.sync.upload(f, name, UploadMetadata(title = t)) }
            phase = Phase.Queued
        }

        fun send() {
            val s = session ?: return
            phase = Phase.Sending
            scope.launch {
                val list = jobs()
                if (list.isEmpty()) { phase = Phase.Failed(L("Die Dateien konnten nicht vorbereitet werden.")); return@launch }
                if (!online) { queue(list); return@launch }
                try {
                    for ((f, name, t) in list) s.api.upload(f, name, UploadMetadata(title = t))
                    phase = Phase.Sent
                    s.sync.scope.launch { delay(3000); s.sync.sync() }
                } catch (e: Exception) {
                    phase = Phase.Failed(e.userText)
                }
            }
        }

        Box(Modifier.fillMaxSize().clickable(enabled = phase !is Phase.Sending) { finish() }, contentAlignment = Alignment.Center) {
            Column(
                Modifier.padding(20.dp).widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Tok.background).clickable(enabled = false) {}.imePadding(),
            ) {
                Box(Modifier.fillMaxWidth().padding(8.dp)) {
                    TextButton(onClick = { finish() }, modifier = Modifier.align(Alignment.CenterStart)) { Text(L("Abbrechen")) }
                    Text(L("Zu Leafdoc"), fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
                    if (phase == Phase.Ready && session != null) TextButton(onClick = { send() }, modifier = Modifier.align(Alignment.CenterEnd)) {
                        Text(if (online) L("Hochladen") else L("Vormerken"), fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                    when (val p = phase) {
                        Phase.Loading -> Status(null, Tok.secondary, L("Lade …"), "")
                        Phase.Sending -> Status(null, Tok.secondary, L("Wird hochgeladen …"), "")
                        Phase.Sent -> Status(Icons.Filled.CheckCircle, Tok.green, L("Hochgeladen"), L("Dein Server verarbeitet das Dokument jetzt."))
                        Phase.Queued -> Status(Icons.Filled.Schedule, Tok.orange, L("Vorgemerkt"), L("Wird gesendet, sobald du die App öffnest."))
                        is Phase.Failed -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Icon(Icons.Filled.Warning, null, tint = Tok.orange, modifier = Modifier.size(46.dp))
                            Text(p.text, textAlign = TextAlign.Center)
                            if (files.isNotEmpty() && session != null) {
                                Button(onClick = { send() }) { Text(L("Erneut versuchen")) }
                                TextButton(onClick = { scope.launch { queue(jobs()) } }) { Text(L("Für später vormerken")) }
                            }
                        }
                        Phase.Ready -> if (session == null) Status(Icons.Filled.ManageAccounts, Tok.secondary, L("Kein Konto"), L("Öffne zuerst Leafdoc und melde dich an."))
                        else {
                            ch.rolfwalker.leafdoc.ui.Section(L("Dateien")) {
                                files.forEachIndexed { i, f ->
                                    if (i > 0) ch.rolfwalker.leafdoc.ui.RowDivider(52.dp)
                                    ch.rolfwalker.leafdoc.ui.ListRow(f.fileName, if (f.size > 0) Fmt.bytes(f.size) else null,
                                        leading = { Icon(if (f.isImage) Icons.Filled.Image else Icons.Filled.Description, null, tint = Tok.accent) })
                                }
                            }
                            if (resultCount == 1) ch.rolfwalker.leafdoc.ui.Section {
                                OutlinedTextField(title, { title = it }, label = { Text(L("Titel (optional)")) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(12.dp))
                            }
                            if (canMerge) ch.rolfwalker.leafdoc.ui.Section {
                                ch.rolfwalker.leafdoc.ui.ToggleRow(L("Bilder zu einem PDF zusammenfassen"), mergeImages) { mergeImages = it }
                            }
                            val name = if (session.isDemo) "Demo" else (Uri.parse(session.account.serverUrl).host ?: session.account.serverUrl)
                            Text(if (online) L("Ziel: %s. Das Dokument landet in der Inbox deines Servers.", name)
                                else L("Ohne Verbindung zu %s wird die Datei vorgemerkt und beim nächsten Öffnen der App gesendet.", name),
                                fontSize = 12.sp, color = Tok.secondary, modifier = Modifier.padding(horizontal = 32.dp, vertical = 4.dp))
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Status(icon: ImageVector?, color: Color, title: String, text: String) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.size(54.dp)) else CircularProgressIndicator()
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (text.isNotEmpty()) Text(text, color = Tok.secondary, textAlign = TextAlign.Center)
        }
    }
}

