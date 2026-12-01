package ch.rolfwalker.leafdoc.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MoveDown
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.leafdoc.api.ApiError
import ch.rolfwalker.leafdoc.api.PdfEditMode
import ch.rolfwalker.leafdoc.api.PdfEditOperation
import ch.rolfwalker.leafdoc.api.userText
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.store.Pdf
import ch.rolfwalker.leafdoc.sync.editPdf
import ch.rolfwalker.leafdoc.ui.EmptyState
import ch.rolfwalker.leafdoc.ui.LocalNav
import ch.rolfwalker.leafdoc.ui.LocalSession
import ch.rolfwalker.leafdoc.ui.Screen
import ch.rolfwalker.leafdoc.ui.Tok
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Page workspace: one document is distributed onto one or more "lanes" (= result documents). Port of EditorModel. */
class EditorModel(val docTitle: String) {
    data class PageItem(val id: String = UUID.randomUUID().toString(), val source: Int, val rotation: Int = 0)
    data class Lane(val id: String = UUID.randomUUID().toString(), val title: String, val pages: List<PageItem>)

    var lanes by mutableStateOf<List<Lane>>(emptyList())
    var selection by mutableStateOf<Set<String>>(emptySet())
    var mode by mutableStateOf(PdfEditMode.NEW_VERSION)
    var file: File? = null
    var sourcePages = 0
    private val history = mutableStateListOf<List<Lane>>()
    private val thumbCache = HashMap<Int, Bitmap?>()

    val canUndo get() = history.isNotEmpty()
    val pageCount get() = lanes.sumOf { it.pages.size }
    val multi get() = lanes.size > 1

    fun load(f: File) {
        if (lanes.isNotEmpty()) return
        file = f
        sourcePages = Pdf.pageCount(f)
        lanes = listOf(Lane(title = docTitle, pages = (1..maxOf(sourcePages, 1)).map { PageItem(source = it) }))
    }

    fun thumbnail(source: Int): Bitmap? = synchronized(thumbCache) { thumbCache.getOrPut(source) { file?.let { Pdf.render(it, source - 1, 220) } } }

    private fun partTitle() = L("%s (Teil %d)", docTitle, lanes.size + 1)
    private fun snapshot() { history += lanes; if (history.size > 50) history.removeAt(0) }
    fun undo() { history.removeLastOrNull()?.let { lanes = it; selection = emptySet() } }
    fun toggle(id: String) { selection = if (id in selection) selection - id else selection + id }

    private fun mutateSelected(f: (PageItem) -> PageItem) {
        snapshot()
        lanes = lanes.map { l -> l.copy(pages = l.pages.map { if (it.id in selection) f(it) else it }) }
    }

    fun rotate(deg: Int) = mutateSelected { it.copy(rotation = ((it.rotation + deg) % 360 + 360) % 360) }

    fun deleteSelected() {
        snapshot()
        lanes = lanes.map { l -> l.copy(pages = l.pages.filter { it.id !in selection }) }
        selection = emptySet()
        cleanup()
    }

    fun duplicateSelected() {
        snapshot()
        lanes = lanes.map { l -> l.copy(pages = l.pages.flatMap { p -> if (p.id in selection) listOf(p, PageItem(source = p.source, rotation = p.rotation)) else listOf(p) }) }
        selection = emptySet()
    }

    fun extractSelected() { if (selection.isNotEmpty()) move(orderedSelection(), null) }
    private fun orderedSelection() = lanes.flatMap { it.pages }.filter { it.id in selection }.map { it.id }

    /** Splits the lane after the given page into two documents. */
    fun split(after: String) {
        val li = lanes.indexOfFirst { l -> l.pages.any { it.id == after } }.takeIf { it >= 0 } ?: return
        val pi = lanes[li].pages.indexOfFirst { it.id == after }
        if (pi >= lanes[li].pages.lastIndex) return
        snapshot()
        val l = lanes[li]
        val title = partTitle()
        lanes = lanes.toMutableList().apply {
            set(li, l.copy(pages = l.pages.take(pi + 1)))
            add(li + 1, Lane(title = title, pages = l.pages.drop(pi + 1)))
        }
    }

    fun mergeWithPrevious(laneId: String) {
        val li = lanes.indexOfFirst { it.id == laneId }; if (li <= 0) return
        snapshot()
        lanes = lanes.toMutableList().apply { set(li - 1, this[li - 1].copy(pages = this[li - 1].pages + this[li].pages)); removeAt(li) }
    }

    fun removeLane(laneId: String) { if (lanes.size > 1) { snapshot(); lanes = lanes.filter { it.id != laneId } } }
    fun addEmptyLane() { snapshot(); lanes = lanes + Lane(title = partTitle(), pages = emptyList()) }
    fun renameLane(laneId: String, title: String) { lanes = lanes.map { if (it.id == laneId) it.copy(title = title) else it } }

    /** Moves pages into a lane (null = new lane), optionally before a certain page. */
    fun move(ids: List<String>, toLane: String?, before: String? = null) {
        if (ids.isEmpty()) return
        snapshot()
        val moved = lanes.flatMap { it.pages }.filter { it.id in ids }.sortedBy { ids.indexOf(it.id) }
        var out = lanes.map { l -> l.copy(pages = l.pages.filter { it.id !in ids }) }
        val ti = toLane?.let { id -> out.indexOfFirst { it.id == id } } ?: -1
        out = if (ti >= 0) out.toMutableList().apply {
            val pages = this[ti].pages.toMutableList()
            val at = before?.let { b -> pages.indexOfFirst { it.id == b } }?.takeIf { it >= 0 } ?: pages.size
            pages.addAll(at, moved)
            set(ti, this[ti].copy(pages = pages))
        } else out + Lane(title = L("%s (Teil %d)", docTitle, out.size + 1), pages = moved)
        lanes = out
        selection = emptySet()
        cleanup()
    }

    private fun cleanup() {
        val keep = lanes.filter { it.pages.isNotEmpty() }
        lanes = keep.ifEmpty { listOf(Lane(title = docTitle, pages = emptyList())) }
        if (multi && mode == PdfEditMode.NEW_VERSION) mode = PdfEditMode.NEW_DOCUMENTS
    }

    val operations: List<PdfEditOperation> get() = lanes.flatMapIndexed { i, l -> l.pages.map { PdfEditOperation(it.source, it.rotation, i) } }

    val hasChanges: Boolean
        get() {
            if (lanes.size != 1) return true
            val p = lanes[0].pages
            return p.size != sourcePages || p.withIndex().any { (i, it) -> it.source != i + 1 || it.rotation != 0 }
        }
}

private val laneColors = listOf(Color(0xFF34C759), Color(0xFF007AFF), Color(0xFFFF9500), Color(0xFFAF52DE), Color(0xFFFF2D55))

@Composable
fun PdfEditorScreen(docId: Int) {
    val session = LocalSession.current
    val sync = session.sync
    val nav = LocalNav.current
    val doc = session.library.doc(docId)
    val model = remember(docId) { EditorModel(doc?.title ?: "") }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(docId) {
        try {
            val f = sync.ensureFile(docId)
            withContext(Dispatchers.IO) { model.load(f) }
            loaded = true
        } catch (e: Exception) {
            loadError = if (e is ApiError.Offline) L("Die Datei ist nicht auf dem Gerät. Halte das Dokument offline, um es hier zu bearbeiten.") else e.userText
        }
    }

    Screen(
        L("Seiten bearbeiten"),
        actions = {
            TextButton(onClick = {
                sync.editPdf(docId, model.operations, model.mode, doc?.title ?: "")
                nav.pop()
            }, enabled = loaded && model.hasChanges && model.pageCount > 0) { Text(L("Anwenden"), fontWeight = FontWeight.Bold) }
        },
        bottomBar = {
            if (loaded) Column(Modifier.background(Tok.card)) {
                Footer(model, sync.network.isOnline)
                BottomAppBar(containerColor = Tok.card) {
                    val on = model.selection.isNotEmpty()
                    IconButton(onClick = { model.rotate(-90) }, enabled = on) { Icon(Icons.Filled.RotateLeft, L("Links")) }
                    IconButton(onClick = { model.rotate(90) }, enabled = on) { Icon(Icons.Filled.RotateRight, L("Rechts")) }
                    IconButton(onClick = { model.duplicateSelected() }, enabled = on) { Icon(Icons.Filled.LibraryAdd, L("Duplizieren")) }
                    IconButton(onClick = { model.extractSelected() }, enabled = on) { Icon(Icons.Filled.ContentCut, L("Neues Dok.")) }
                    IconButton(onClick = { model.deleteSelected() }, enabled = on) { Icon(Icons.Filled.Delete, L("Löschen"), tint = if (on) Tok.red else Tok.tertiary) }
                    IconButton(onClick = { model.undo() }, enabled = model.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, L("Zurück")) }
                }
            }
        },
    ) { pad ->
        when {
            loaded -> LazyColumn(Modifier.fillMaxSize().background(Tok.background), contentPadding = PaddingValues(16.dp, pad.calculateTopPadding() + 8.dp, 16.dp, pad.calculateBottomPadding() + 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(model.lanes, key = { it.id }) { lane -> LaneView(model, lane) }
                item { NewLane(model) }
            }
            loadError != null -> EmptyState(Icons.Filled.CloudOff, L("Dokument nicht verfügbar"), loadError, Modifier.padding(top = pad.calculateTopPadding() + 60.dp))
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun Footer(m: EditorModel, online: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val options = if (m.multi) listOf(PdfEditMode.NEW_DOCUMENTS to L("Neue Dokumente"), PdfEditMode.REPLACE to L("Original ersetzen"))
        else listOf(PdfEditMode.NEW_VERSION to L("Neue Version"), PdfEditMode.NEW_DOCUMENTS to L("Neues Dokument"))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (mode, label) ->
                SegmentedButton(m.mode == mode, { m.mode = mode }, SegmentedButtonDefaults.itemShape(i, options.size)) { Text(label, fontSize = 13.sp) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (online) Icons.Filled.Info else Icons.Filled.WifiOff, null, tint = Tok.secondary, modifier = Modifier.size(14.dp))
            Text(if (online) "${L("%d Dokumente", m.lanes.size)} · ${L("%d Seiten", m.pageCount)} · ${L("wird auf dem Server verarbeitet (edit_pdf)")}"
            else L("Offline: die Änderung wird gesammelt und später gesendet"), fontSize = 12.sp, color = Tok.secondary)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LaneView(m: EditorModel, lane: EditorModel.Lane) {
    val idx = m.lanes.indexOfFirst { it.id == lane.id }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Tok.card)) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(laneColors[idx.coerceAtLeast(0) % laneColors.size]))
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(lane.title, { m.renameLane(lane.id, it) }, singleLine = true, textStyle = TextStyle(color = Tok.label, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(Tok.accent), modifier = Modifier.weight(1f))
                Text(L("%d S.", lane.pages.size), fontSize = 12.sp, color = Tok.secondary)
                if (m.selection.isNotEmpty()) OutlinedButton(onClick = { m.move(m.lanes.flatMap { it.pages }.filter { it.id in m.selection }.map { it.id }, lane.id) },
                    contentPadding = PaddingValues(horizontal = 10.dp)) { Icon(Icons.Filled.MoveDown, null, Modifier.size(16.dp)); Text(" " + tr3("Hierher", "Here"), fontSize = 13.sp) }
                if (m.multi) Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, null) }
                    DropdownMenu(menu, { menu = false }) {
                        if (idx > 0) DropdownMenuItem(text = { Text(L("Mit vorherigem verbinden")) }, leadingIcon = { Icon(Icons.Filled.VerticalAlignTop, null) }, onClick = { menu = false; m.mergeWithPrevious(lane.id) })
                        DropdownMenuItem(text = { Text(L("Spur entfernen"), color = Tok.red) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Tok.red) }, onClick = { menu = false; m.removeLane(lane.id) })
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth().heightIn(min = 60.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 3) {
                lane.pages.forEachIndexed { n, page -> Box(Modifier.weight(1f)) { PageTile(m, page, n + 1) } }
                repeat((3 - lane.pages.size % 3) % 3) { Box(Modifier.weight(1f)) }
            }
            if (lane.pages.isEmpty()) Text(L("Seiten hierher ziehen"), fontSize = 13.sp, color = Tok.secondary, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

private fun tr3(de: String, en: String) = ch.rolfwalker.leafdoc.core.tr(de, en)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PageTile(m: EditorModel, page: EditorModel.PageItem, number: Int) {
    val selected = page.id in m.selection
    val quarter = page.rotation == 90 || page.rotation == 270
    val rotation by animateFloatAsState(page.rotation.toFloat(), label = "rot")
    val thumb by produceState<Bitmap?>(null, page.source) { value = withContext(Dispatchers.IO) { m.thumbnail(page.source) } }
    var menu by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.707f).clip(RoundedCornerShape(4.dp)).background(Tok.fill)
                .border(if (selected) 3.dp else 0.dp, if (selected) Tok.accent else Color.Transparent, RoundedCornerShape(4.dp))
                .combinedClickable(onClick = { m.toggle(page.id) }, onLongClick = { menu = true }),
            contentAlignment = Alignment.Center,
        ) {
            thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().rotate(rotation).scale(if (quarter) 0.72f else 1f)) }
            if (selected) Icon(Icons.Filled.CheckCircle, null, tint = Tok.accent, modifier = Modifier.align(Alignment.TopStart).padding(4.dp).size(20.dp).background(Color.White, RoundedCornerShape(10.dp)))
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text(L("Hier trennen")) }, leadingIcon = { Icon(Icons.Filled.ContentCut, null) }, onClick = { menu = false; m.split(page.id) })
                DropdownMenuItem(text = { Text(L("Rechts drehen")) }, leadingIcon = { Icon(Icons.Filled.RotateRight, null) }, onClick = { menu = false; m.selection = setOf(page.id); m.rotate(90) })
                DropdownMenuItem(text = { Text(L("Löschen"), color = Tok.red) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Tok.red) }, onClick = { menu = false; m.selection = setOf(page.id); m.deleteSelected() })
            }
        }
        Text(L("S. %d", number), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Tok.secondary)
    }
}

@Composable
private fun NewLane(m: EditorModel) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(2.dp, Tok.tertiary, RoundedCornerShape(16.dp)).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Filled.AddBox, null, tint = Tok.secondary, modifier = Modifier.size(30.dp))
        Text(L("Neues Dokument"), fontWeight = FontWeight.SemiBold, color = Tok.secondary)
        Text(tr3("Seiten auswählen und «Neues Dok.» tippen, oder eine leere Spur anlegen", "Select pages and tap «New doc.», or add an empty lane"), fontSize = 12.sp, color = Tok.secondary)
        OutlinedButton(onClick = { m.addEmptyLane() }) { Text(L("Leere Spur")) }
    }
}

