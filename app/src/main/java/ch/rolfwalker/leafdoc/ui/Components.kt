package ch.rolfwalker.leafdoc.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.leafdoc.app.Session
import ch.rolfwalker.leafdoc.core.Fmt
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.store.OfflineState
import ch.rolfwalker.leafdoc.store.Tag
import kotlinx.coroutines.delay

// ---- session and navigation ----------------------------------------------------------------------------------------

val LocalSession = staticCompositionLocalOf<Session> { error("no session") }

/** A navigation stack per tab (NavigationStack on iOS). */
class NavStack {
    val entries = mutableStateListOf<Route>()
    fun push(r: Route) { entries += r }
    fun pop() { if (entries.isNotEmpty()) entries.removeAt(entries.lastIndex) }
    fun popToRoot() { entries.clear() }
    fun reset(vararg r: Route) { entries.clear(); entries.addAll(r) }
    val canPop: Boolean get() = entries.isNotEmpty()
}

val LocalNav = compositionLocalOf { NavStack() }

/** Shows the root or the top of the stack, with system back popping. */
@Composable
fun NavHostStack(stack: NavStack, root: @Composable () -> Unit) {
    BackHandler(enabled = stack.canPop) { stack.pop() }
    CompositionLocalProvider(LocalNav provides stack) {
        val top = stack.entries.lastOrNull()
        if (top == null) root() else androidx.compose.runtime.key(stack.entries.size, top) { RouteView(top) }
    }
}

// ---- screen scaffold -----------------------------------------------------------------------------------------------

/** A screen with a title bar (back arrow when pushed) on the grouped background, like an iOS List screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Screen(
    title: String,
    actions: @Composable RowScope.() -> Unit = {},
    leading: (@Composable () -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
    floating: @Composable () -> Unit = {},
    onBack: (() -> Unit)? = null,
    showScan: Boolean = true,
    content: @Composable (PaddingValues) -> Unit,
) {
    val nav = LocalNav.current
    // Tab roots get the large Material title and the scan button; pushed screens a compact bar.
    val root = !nav.canPop && onBack == null
    val scan = LocalScanAction.current
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = if (root) Modifier.nestedScroll(behavior.nestedScrollConnection) else Modifier,
        containerColor = Tok.background,
        topBar = {
            val barTitle: @Composable () -> Unit = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            val navigation: @Composable () -> Unit = {
                    when {
                        onBack != null -> IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L("Zurück")) }
                        nav.canPop -> IconButton(onClick = { nav.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L("Zurück")) }
                        else -> leading?.invoke()
                    }
                }
            val colors = TopAppBarDefaults.topAppBarColors(containerColor = Tok.background, scrolledContainerColor = Tok.card)
            if (root) MediumTopAppBar(barTitle, navigationIcon = navigation, actions = actions, colors = colors, scrollBehavior = behavior)
            else TopAppBar(barTitle, navigationIcon = navigation, actions = actions, colors = colors)
        },
        bottomBar = bottomBar,
        floatingActionButton = {
            floating()
            if (root && showScan && scan != null) ExtendedFloatingActionButton(
                onClick = scan, icon = { Icon(Icons.Filled.DocumentScanner, null) }, text = { Text(L("Scannen")) },
            )
        },
        content = content,
    )
}

/** Set on the phone layout: screens at the root of a tab offer the scan button. */
val LocalScanAction = compositionLocalOf<(() -> Unit)?> { null }

/** A screen whose content is a grouped list (LazyColumn with sections). */
@Composable
fun ListScreen(
    title: String,
    actions: @Composable RowScope.() -> Unit = {},
    leading: (@Composable () -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
    onBack: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) = Screen(title, actions, leading, bottomBar, onBack = onBack, showScan = false) { pad ->
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 24.dp), content = content)
}

// ---- grouped list building blocks ----------------------------------------------------------------------------------

/** An inset grouped section (header, rounded card with rows separated by hairlines, footer). */
@Composable
fun Section(header: String? = null, footer: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (header != null) Text(header, style = MaterialTheme.typography.titleSmall, color = Tok.accent, modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 8.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Tok.card), content = content)
        if (footer != null) Text(footer, style = MaterialTheme.typography.bodySmall, color = Tok.secondary, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp))
    }
}

fun LazyListScope.section(header: String? = null, footer: String? = null, key: Any? = null, content: @Composable ColumnScope.() -> Unit) =
    item(key = key) { Section(header, footer, content = content) }

/** Gap between two rows of a group (segmented Material list). */
@Composable
fun RowDivider(@Suppress("UNUSED_PARAMETER") inset: Dp = 16.dp) = HorizontalDivider(thickness = 2.dp, color = Tok.background)

/** A list row: optional leading content, title/subtitle, trailing content; clickable when [onClick] is set. */
@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    titleColor: Color = Tok.label,
    chevron: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).let { if (onClick != null && enabled) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) titleColor else Tok.tertiary, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = Tok.secondary, style = MaterialTheme.typography.bodySmall)
        }
        trailing?.invoke()
        if (chevron) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Tok.tertiary)
    }
}

/** Symbol on a tonal circle in the topic color. */
@Composable
fun IconBadge(icon: ImageVector, hue: Hue, size: Dp = 28.dp) {
    val c = hue.color
    Box(
        Modifier.size(size + 6.dp).clip(CircleShape).background(c.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = c, modifier = Modifier.size(size * 0.65f)) }
}

/** Navigation row with a colored icon tile. */
@Composable
fun HueRow(icon: ImageVector, hue: Hue, title: String, subtitle: String? = null, badge: Int = 0, chevron: Boolean = true, onClick: (() -> Unit)? = null) =
    ListRow(title, subtitle, leading = { IconBadge(icon, hue) }, trailing = if (badge > 0) ({ Text(Fmt.number(badge), color = Tok.secondary) }) else null,
        chevron = chevron && onClick != null, onClick = onClick)

@Composable
fun ToggleRow(title: String, checked: Boolean, subtitle: String? = null, enabled: Boolean = true, leading: (@Composable () -> Unit)? = null, onChange: (Boolean) -> Unit) =
    ListRow(title, subtitle, leading = leading, trailing = { Switch(checked, onChange, enabled = enabled) }, enabled = enabled, onClick = { onChange(!checked) })

/** "Label ........ value" row. */
@Composable
fun ValueRow(title: String, value: String, valueColor: Color = Tok.secondary, onClick: (() -> Unit)? = null) =
    ListRow(title, trailing = {
        Text(value, color = valueColor, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 220.dp))
    }, chevron = onClick != null, onClick = onClick)

/** Centered empty-state (ContentUnavailableView). */
@Composable
fun EmptyState(icon: ImageVector, title: String, text: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = Tok.secondary, modifier = Modifier.size(48.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (!text.isNullOrEmpty()) Text(text, color = Tok.secondary, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))

/** Small capsule with text (suggestions, metadata). */
@Composable
fun Chip(text: String, icon: ImageVector? = null, small: Boolean = false) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = if (small) 8.dp else 12.dp, vertical = if (small) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(12.dp), tint = Tok.label)
        Text(text, fontSize = if (small) 11.sp else 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---- tags ----------------------------------------------------------------------------------------------------------

@Composable
fun TagChip(tag: Tag, large: Boolean = false) {
    val c = tag.color
    Row(
        Modifier.clip(CircleShape).background(c.copy(alpha = 0.16f)).padding(horizontal = if (large) 11.dp else 7.dp, vertical = if (large) 5.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(if (large) 8.dp else 6.dp).clip(CircleShape).background(c))
        Text(tag.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = if (large) 14.sp else 11.sp, fontWeight = FontWeight.SemiBold,
            color = c.mix(Tok.label, 0.35f))
    }
}

/** Tag chips in one row: at most [max], the rest as "+N". */
@Composable
fun TagChips(ids: List<Int>, max: Int = 3, large: Boolean = false) {
    val library = LocalSession.current.library
    val tags = ids.mapNotNull { library.tag(it) }
    if (tags.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        tags.take(max).forEach { Box(Modifier.weight(1f, fill = false)) { TagChip(it, large) } }
        if (tags.size > max) Text("+${tags.size - max}", fontSize = 11.sp, color = Tok.secondary)
    }
}

// ---- document visuals ----------------------------------------------------------------------------------------------

/** Thumbnail in fixed A4 aspect ratio, cropped (long receipts never blow up the tile). */
@Composable
fun DocThumbnail(id: Int, modifier: Modifier = Modifier) {
    val sync = LocalSession.current.sync
    val online = sync.network.isOnline
    val image by produceState<Bitmap?>(sync.thumbs.cached(id), id, online, sync.fileRevision) {
        if (value == null) value = sync.thumbs.image(id, online)
    }
    Box(
        modifier.aspectRatio(0.707f).clip(RoundedCornerShape(8.dp)).background(Tok.fill).border(BorderStroke(0.5.dp, Tok.separator), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        val img = image
        if (img != null) Image(img.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        else Icon(Icons.Filled.Description, null, tint = Tok.tertiary)
    }
}

@Composable
fun OfflineBadge(state: OfflineState, size: Dp = 14.dp) = when (state) {
    OfflineState.PINNED -> Icon(Icons.Filled.DownloadForOffline, null, tint = Tok.accent, modifier = Modifier.size(size))
    OfflineState.CACHED -> Icon(Icons.Filled.CheckCircle, null, tint = Tok.accent.copy(alpha = 0.7f), modifier = Modifier.size(size))
    OfflineState.REMOTE -> Icon(Icons.Filled.CloudQueue, null, tint = Tok.tertiary, modifier = Modifier.size(size))
}

/** Small status strip at the top of lists: sync state, offline, waiting changes. */
@Composable
fun SyncBanner(modifier: Modifier = Modifier, onTap: () -> Unit = {}) {
    val sync = LocalSession.current.sync
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Tok.card).clickable(onClick = onTap).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val style = MaterialTheme.typography.bodySmall
        when {
            sync.isSyncing -> {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                Text(sync.statusText.ifEmpty { L("Synchronisiere…") }, style = style, maxLines = 1, modifier = Modifier.weight(1f))
            }
            !sync.network.isOnline -> {
                Icon(Icons.Filled.WifiOff, null, tint = Tok.orange, modifier = Modifier.size(16.dp))
                Text(if (sync.pendingCount > 0) L("Offline · %d Änderungen warten", sync.pendingCount) else L("Offline · lokale Daten"), style = style, modifier = Modifier.weight(1f))
            }
            sync.conflicts.isNotEmpty() -> {
                Icon(Icons.Filled.Warning, null, tint = Tok.orange, modifier = Modifier.size(16.dp))
                Text(L("%d Konflikte zu lösen", sync.conflicts.size), style = style, modifier = Modifier.weight(1f))
            }
            sync.lastError != null -> {
                Icon(Icons.Filled.Error, null, tint = Tok.red, modifier = Modifier.size(16.dp))
                Text(sync.lastError ?: "", style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            else -> {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Tok.green))
                Text(sync.lastSync?.let { L("Synchronisiert · %s", Fmt.relative(it)) } ?: L("Noch nicht synchronisiert"), style = style, modifier = Modifier.weight(1f))
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Tok.tertiary, modifier = Modifier.size(16.dp))
    }
}

// ---- search field ----------------------------------------------------------------------------------------------------

/** Material search bar. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, onSubmit: () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.Search, null, tint = Tok.secondary, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, color = Tok.secondary, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            BasicTextField(
                value, onChange, singleLine = true, textStyle = TextStyle(color = Tok.label, fontSize = 16.sp), cursorBrush = SolidColor(Tok.accent),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) Icon(Icons.Filled.Cancel, L("Löschen"), tint = Tok.tertiary, modifier = Modifier.size(18.dp).clickable { onChange("") })
    }
}

// ---- sheets and banners --------------------------------------------------------------------------------------------

/** Bottom sheet with an iOS-like title bar ([cancel] left, [done] right). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(
    title: String,
    onDismiss: () -> Unit,
    cancel: String? = null,
    done: String? = null,
    doneEnabled: Boolean = true,
    onDone: () -> Unit = onDismiss,
    fullHeight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = fullHeight)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Tok.background, dragHandle = null) {
        Column(Modifier.fillMaxWidth().let { if (fullHeight) it.fillMaxSize() else it }) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                if (cancel != null) TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterStart)) { Text(cancel) }
                Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp))
                if (done != null) TextButton(onClick = onDone, enabled = doneEnabled, modifier = Modifier.align(Alignment.CenterEnd)) { Text(done, fontWeight = FontWeight.Bold) }
            }
            content()
        }
    }
}

/** Short message at the top (link copied, suggestion applied …). */
class Flash {
    var text by mutableStateOf<String?>(null)
    fun show(t: String) { text = t }
}

@Composable
fun rememberFlash() = remember { Flash() }

@Composable
fun FlashHost(flash: Flash, modifier: Modifier = Modifier) {
    val t = flash.text ?: return
    LaunchedEffect(t) { delay(2200); flash.text = null }
    Box(modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
        Text(t, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(CircleShape).background(Tok.card).border(0.5.dp, Tok.separator, CircleShape)
            .padding(horizontal = 14.dp, vertical = 9.dp))
    }
}

/** Full-screen dialogs get their own window: keep the status bar icons readable (dark on light). */
@Composable
fun DialogSystemBars() {
    val view = androidx.compose.ui.platform.LocalView.current
    val dark = Tok.dark
    androidx.compose.runtime.SideEffect {
        (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
            androidx.core.view.WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        }
    }
}
