package ch.rolfwalker.leafdoc.ui.screens

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ch.rolfwalker.leafdoc.api.ApiDates
import ch.rolfwalker.leafdoc.api.UploadMetadata
import ch.rolfwalker.leafdoc.core.AppFormat
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.core.tr
import ch.rolfwalker.leafdoc.store.Correspondent
import ch.rolfwalker.leafdoc.store.DocType
import ch.rolfwalker.leafdoc.store.LibraryStore
import ch.rolfwalker.leafdoc.store.PdfTools
import ch.rolfwalker.leafdoc.store.Tag
import ch.rolfwalker.leafdoc.sync.upload
import ch.rolfwalker.leafdoc.ui.Chip
import ch.rolfwalker.leafdoc.ui.ListRow
import ch.rolfwalker.leafdoc.ui.LocalSession
import ch.rolfwalker.leafdoc.ui.RowDivider
import ch.rolfwalker.leafdoc.ui.Screen
import ch.rolfwalker.leafdoc.ui.Section
import ch.rolfwalker.leafdoc.ui.TagChip
import ch.rolfwalker.leafdoc.ui.Tok
import ch.rolfwalker.leafdoc.ui.ValueRow
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/** Recognizes text on the device and suggests correspondent, type and tags from the existing stock. */
object OcrSuggester {
    data class Result(val correspondent: Correspondent? = null, val type: DocType? = null, val tags: List<Tag> = emptyList(), val text: String = "") {
        val isEmpty get() = correspondent == null && type == null && tags.isEmpty()
    }

    suspend fun suggest(image: Bitmap, library: LibraryStore): Result {
        val text = recognize(image)
        val lower = text.lowercase()
        return Result(
            correspondent = library.correspondents.filter { lower.contains(it.name.lowercase()) }.maxByOrNull { it.name.length },
            type = library.types.firstOrNull { lower.contains(it.name.lowercase()) },
            tags = library.tags.filter { !it.isInbox && lower.contains(it.name.lowercase()) }.take(3),
            text = text,
        )
    }

    suspend fun recognize(image: Bitmap): String = suspendCancellableCoroutine { cont ->
        runCatching {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromBitmap(image, 0))
                .addOnSuccessListener { cont.resume(it.text) }
                .addOnFailureListener { cont.resume("") }
        }.onFailure { cont.resume("") }
    }
}

private fun fileName(ctx: Context, uri: Uri): String =
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "Dokument"

/** Copies a content URI into the cache (sharing and pickers only grant temporary access). */
fun copyToCache(ctx: Context, uri: Uri, name: String): File? = runCatching {
    val dir = File(ctx.cacheDir, "incoming").apply { mkdirs() }
    val f = File(dir, System.nanoTime().toString() + "-" + name.replace("/", "-"))
    ctx.contentResolver.openInputStream(uri)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
    f
}.getOrNull()

private enum class MetaSheet { CORR, TYPE, TAGS }

/** Scan or import a document, check the metadata, upload (or queue offline). Full screen like on iOS. */
@Composable
fun ScanFlow(onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { ch.rolfwalker.leafdoc.ui.DialogSystemBars(); ScanContent(onClose) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanContent(onClose: () -> Unit) {
    val session = LocalSession.current
    val library = session.library
    val sync = session.sync
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val pages = remember { mutableStateListOf<Bitmap>() }
    var importedPdf by remember { mutableStateOf<File?>(null) }
    var importedName by remember { mutableStateOf("") }
    var importedPages by remember { mutableStateOf(0) }
    var title by remember { mutableStateOf(L("Scan") + " " + AppFormat.dateTime(System.currentTimeMillis())) }
    var created by remember { mutableStateOf(System.currentTimeMillis()) }
    var correspondent by remember { mutableStateOf<Int?>(null) }
    var type by remember { mutableStateOf<Int?>(null) }
    var tags by remember { mutableStateOf(setOf<Int>()) }
    var sheet by remember { mutableStateOf<MetaSheet?>(null) }
    var suggestion by remember { mutableStateOf<OcrSuggester.Result?>(null) }
    var scannerError by remember { mutableStateOf<String?>(null) }
    val hasContent = pages.isNotEmpty() || importedPdf != null

    suspend fun addImages(uris: List<Uri>) {
        val bmps = withContext(Dispatchers.IO) { uris.mapNotNull { u -> copyToCache(ctx, u, "img.jpg")?.let { f -> PdfTools.loadImage(f, 2400).also { f.delete() } } } }
        pages.addAll(bmps)
    }

    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) GmsDocumentScanningResult.fromActivityResultIntent(r.data)?.pages?.let { list ->
            scope.launch { addImages(list.map { it.imageUri }) }
        }
    }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris -> scope.launch { addImages(uris) } }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val name = fileName(ctx, uri)
            val mime = ctx.contentResolver.getType(uri) ?: ""
            if (mime == "application/pdf" || name.endsWith(".pdf", true)) {
                val f = withContext(Dispatchers.IO) { copyToCache(ctx, uri, name) } ?: return@launch
                importedPdf = f; importedName = name; title = name.substringBeforeLast('.')
                importedPages = withContext(Dispatchers.IO) { ch.rolfwalker.leafdoc.store.Pdf.pageCount(f) }
            } else addImages(listOf(uri))
        }
    }

    fun startScanner() {
        val activity = ctx as? ComponentActivity ?: return
        val options = GmsDocumentScannerOptions.Builder().setGalleryImportAllowed(true).setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL).build()
        GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
            .addOnSuccessListener { scanLauncher.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { scannerError = tr("Der Scanner ist auf diesem Gerät nicht verfügbar (Google Play-Dienste fehlen). Wähle stattdessen Fotos oder eine Datei.",
                "The scanner is not available on this device (Google Play services missing). Pick photos or a file instead.") }
    }

    LaunchedEffect(pages.size) {
        val first = pages.firstOrNull() ?: return@LaunchedEffect
        suggestion = OcrSuggester.suggest(first, library)
    }

    fun upload() {
        val name = title.ifBlank { L("Scan") }.replace("/", "-") + ".pdf"
        val meta = UploadMetadata(title = title, created = ApiDates.dateString(created), correspondent = correspondent, documentType = type, tags = tags.toList())
        val pdf = importedPdf
        scope.launch {
            if (pdf != null) sync.upload(pdf, importedName.ifEmpty { name }, meta)
            else sync.upload(withContext(Dispatchers.Default) { PdfTools.imagesToPdf(pages.toList()) }, name, meta)
            onClose()
        }
    }

    Screen(if (hasContent) L("Neues Dokument") else L("Scannen"), onBack = onClose) { pad ->
        if (!hasContent) {
            Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()).padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Filled.DocumentScanner, null, tint = Tok.accent, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(14.dp))
                Text(L("Dokument hinzufügen"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(L("Scannen, Fotos wählen oder eine Datei importieren. Offline wird der Upload gesammelt und später gesendet."), color = Tok.secondary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { startScanner() }, Modifier.fillMaxWidth().height(50.dp)) { Icon(Icons.Filled.PhotoCamera, null); Text("  " + L("Mit Kamera scannen")) }
                    OutlinedButton(onClick = { photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth().height(50.dp)) {
                        Icon(Icons.Filled.PhotoLibrary, null); Text("  " + L("Fotos wählen"))
                    }
                    OutlinedButton(onClick = { fileLauncher.launch(arrayOf("application/pdf", "image/*")) }, Modifier.fillMaxWidth().height(50.dp)) {
                        Icon(Icons.Filled.Folder, null); Text("  " + L("Datei importieren"))
                    }
                    if (session.isDemo) OutlinedButton(onClick = { pages.add(demoPage()) }, Modifier.fillMaxWidth().height(50.dp)) {
                        Icon(Icons.Filled.AutoFixHigh, null, tint = Tok.purple); Text("  " + L("Beispielseite erzeugen (Demo)"), color = Tok.purple)
                    }
                    scannerError?.let { Text(it, color = Tok.orange, fontSize = 13.sp, textAlign = TextAlign.Center) }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 32.dp)) {
                item {
                    Section(L("Seiten")) {
                        val pdf = importedPdf
                        if (pdf != null) ListRow(L("%s · %d Seiten", importedName.ifEmpty { L("Importiertes PDF") }, importedPages), leading = { Icon(Icons.Filled.PictureAsPdf, null, tint = Tok.red) })
                        else Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pages.forEachIndexed { i, img ->
                                Box {
                                    Image(img.asImageBitmap(), null, Modifier.height(130.dp).clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Fit)
                                    Icon(Icons.Filled.Cancel, null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape).clickable { pages.removeAt(i) })
                                    Text("${i + 1}", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart).padding(4.dp).background(Tok.card, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            Box(Modifier.width(70.dp).height(130.dp).clip(RoundedCornerShape(6.dp)).background(Tok.fill).clickable { startScanner() }, contentAlignment = Alignment.Center) { Icon(Icons.Filled.Add, null) }
                            Box(Modifier.width(60.dp).height(130.dp).clip(RoundedCornerShape(6.dp)).background(Tok.fill)
                                .clickable { photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentAlignment = Alignment.Center) { Icon(Icons.Filled.AddPhotoAlternate, null) }
                        }
                    }
                }
                val s = suggestion
                if (s != null && !s.isEmpty && correspondent == null && type == null) item {
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.AutoAwesome, null, tint = Tok.accent, modifier = Modifier.size(18.dp)); Text(L("Auf dem Gerät erkannt"), fontWeight = FontWeight.Bold)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                s.correspondent?.let { Chip(it.name) }; s.type?.let { Chip(it.name) }; s.tags.forEach { TagChip(it) }
                            }
                            Button(onClick = { correspondent = s.correspondent?.id; type = s.type?.id; tags = s.tags.map { it.id }.toSet() }) { Text(L("Übernehmen")) }
                        }
                    }
                }
                item {
                    Section(L("Details")) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            InlineField(title, L("Titel"), align = TextAlign.Start, modifier = Modifier.fillMaxWidth()) { title = it }
                        }
                        RowDivider()
                        DateRow(L("Datum"), created) { created = it }
                        RowDivider()
                        ValueRow(L("Korrespondent"), library.correspondent(correspondent)?.name ?: L("Keine")) { sheet = MetaSheet.CORR }
                        RowDivider()
                        ValueRow(L("Dokumenttyp"), library.type(type)?.name ?: L("Keine")) { sheet = MetaSheet.TYPE }
                        RowDivider()
                        ListRow(L("Tags"), chevron = true, trailing = {
                            if (tags.isEmpty()) Text(L("Inbox (Standard)"), color = Tok.secondary)
                            else FlowRow(Modifier.width(200.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) { tags.mapNotNull { library.tag(it) }.forEach { TagChip(it) } }
                        }) { sheet = MetaSheet.TAGS }
                    }
                }
                item {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Button(onClick = { upload() }, Modifier.fillMaxWidth().height(54.dp)) {
                            Icon(Icons.Filled.CloudUpload, null); Text("  " + if (sync.network.isOnline) L("Hochladen") else L("In Warteschlange legen"), fontWeight = FontWeight.Bold)
                        }
                        Text(if (sync.network.isOnline) L("Das Dokument wird sofort hochgeladen und serverseitig verarbeitet.")
                        else L("Offline: Das Dokument wird gespeichert und automatisch hochgeladen, sobald wieder eine Verbindung besteht."),
                            fontSize = 12.sp, color = Tok.secondary, modifier = Modifier.padding(16.dp, 6.dp))
                    }
                }
            }
        }
    }
    when (sheet) {
        MetaSheet.CORR -> ChoiceSheet(L("Korrespondent"), library.correspondentItems, correspondent, onDismiss = { sheet = null }) { correspondent = it }
        MetaSheet.TYPE -> ChoiceSheet(L("Dokumenttyp"), library.typeItems, type, onDismiss = { sheet = null }) { type = it }
        MetaSheet.TAGS -> TagPickerSheet(L("Tags"), tags, onDismiss = { sheet = null }) { tags = it }
        null -> {}
    }
}

/** Creates a realistic sample page (for testing in the emulator without a camera). */
private fun demoPage(): Bitmap {
    val bmp = Bitmap.createBitmap(1240, 1754, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(AColor.WHITE)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AColor.BLACK; typeface = Typeface.DEFAULT_BOLD; textSize = 54f }
    c.drawText("Elektra Zürich", 120f, 170f, p)
    p.textSize = 44f; c.drawText(if (ch.rolfwalker.leafdoc.core.Lang.isEnglish) "Invoice district heating October 2026" else "Rechnung Fernwärme Oktober 2026", 120f, 400f, p)
    p.typeface = Typeface.DEFAULT; p.textSize = 36f
    c.drawText(if (ch.rolfwalker.leafdoc.core.Lang.isEnglish) "Invoice amount CHF 96.40" else "Rechnungsbetrag CHF 96.40", 120f, 510f, p)
    c.drawText(if (ch.rolfwalker.leafdoc.core.Lang.isEnglish) "payable by 02.11.2026" else "zahlbar bis 02.11.2026", 120f, 560f, p)
    return bmp
}
