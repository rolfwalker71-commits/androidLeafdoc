package ch.rolfwalker.leafdoc.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import ch.rolfwalker.leafdoc.LeafdocApp
import ch.rolfwalker.leafdoc.R
import ch.rolfwalker.leafdoc.app.AppModel
import ch.rolfwalker.leafdoc.core.AppFormat
import ch.rolfwalker.leafdoc.core.Fmt
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Home screen widgets (new on Android): «Zuletzt hinzugefügt» and «Statistik». Data from the local stock of the active account. */
object Widgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    /** Debounced refresh after a sync or a local change. */
    fun refresh(ctx: Context) {
        job?.cancel()
        job = scope.launch {
            delay(1500)
            runCatching { RecentWidget().updateAll(ctx.applicationContext) }
            runCatching { StatsWidget().updateAll(ctx.applicationContext) }
        }
    }

    internal fun open(ctx: Context, link: String) =
        actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link), ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))

    internal data class RecentItem(val id: Int, val title: String, val subtitle: String, val thumb: Bitmap?)
    internal data class Stats(val docs: Int, val inbox: Int, val pages: Int, val new30: Int)

    /** Snapshot of the data, read on the main thread (the stores are Compose state). */
    internal suspend fun recent(ctx: Context, n: Int): List<RecentItem>? = withContext(Dispatchers.Main) {
        LeafdocApp.ensureInit(ctx)
        val s = AppModel.session ?: return@withContext null
        val lib = s.library
        lib.docs.sortedByDescending { it.added }.take(n).map { d ->
            RecentItem(d.id, d.title, listOfNotNull(lib.correspondent(d.correspondent)?.name, AppFormat.shortDay(d.created)).joinToString(" · "), null) to s.files.thumbFor(d.id)
        }.let { list ->
            withContext(Dispatchers.IO) {
                list.map { (item, f) -> item.copy(thumb = if (f.exists()) BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = 2 }) else null) }
            }
        }
    }

    internal suspend fun stats(ctx: Context): Stats? = withContext(Dispatchers.Main) {
        LeafdocApp.ensureInit(ctx)
        val lib = AppModel.session?.library ?: return@withContext null
        Stats(lib.docs.size, lib.inboxCount, lib.totalPages, lib.addedSince(30))
    }
}

private val green = Color(0xFF1F9E57)

@Composable
private fun bg() = GlanceTheme.colors.widgetBackground
@Composable
private fun fg() = GlanceTheme.colors.onSurface
@Composable
private fun secondary() = GlanceTheme.colors.onSurfaceVariant

@Composable
private fun Header(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(R.drawable.ic_stat_leaf), null, GlanceModifier.size(16.dp).background(ColorProvider(green)).cornerRadius(5.dp).padding(2.dp))
        Spacer(GlanceModifier.width(6.dp))
        Text(title, style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, color = fg()), maxLines = 1)
    }
}

@Composable
private fun NoAccount() {
    Column(GlanceModifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Leafdoc", style = TextStyle(fontWeight = FontWeight.Bold, color = fg()))
        Text(L("Öffne zuerst Leafdoc und melde dich an."), style = TextStyle(fontSize = 12.sp, color = secondary()))
    }
}

// ---- Zuletzt hinzugefügt ----

class RecentWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val items = Widgets.recent(context, 6)
        provideContent { GlanceTheme { Content(items) } }
    }

    @Composable
    private fun Content(items: List<Widgets.RecentItem>?) {
        val ctx = LocalContext.current
        val size = LocalSize.current
        Box(GlanceModifier.fillMaxSize().background(bg()).cornerRadius(20.dp).padding(12.dp).clickable(Widgets.open(ctx, "leafdoc://dashboard"))) {
            if (items == null) { NoAccount(); return@Box }
            Column(GlanceModifier.fillMaxSize()) {
                Header(L("Zuletzt hinzugefügt"))
                Spacer(GlanceModifier.height(8.dp))
                if (items.isEmpty()) Text(L("Keine Dokumente"), style = TextStyle(fontSize = 12.sp, color = secondary()))
                val wide = size.width >= 250.dp
                if (wide && size.height < 200.dp) {
                    // Row of thumbnails
                    val n = ((size.width.value - 24) / 70).toInt().coerceIn(1, items.size.coerceAtLeast(1))
                    Row(GlanceModifier.fillMaxWidth().fillMaxHeight()) {
                        items.take(n).forEach { d ->
                            Column(GlanceModifier.width(((size.width.value - 24) / n).dp).padding(end = 6.dp).clickable(Widgets.open(ctx, "leafdoc://document/${d.id}"))) {
                                Thumb(d, GlanceModifier.fillMaxWidth().height((size.height.value - 78).coerceAtLeast(30f).dp))
                                Text(d.title, style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = fg()), maxLines = 2)
                            }
                        }
                    }
                } else {
                    val rows = ((size.height.value - 40) / 48).toInt().coerceIn(1, 6)
                    items.take(rows).forEach { d ->
                        Row(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp).clickable(Widgets.open(ctx, "leafdoc://document/${d.id}")), verticalAlignment = Alignment.CenterVertically) {
                            Thumb(d, GlanceModifier.width(30.dp).height(42.dp))
                            Spacer(GlanceModifier.width(8.dp))
                            Column(GlanceModifier.defaultWeight()) {
                                Text(d.title, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = fg()), maxLines = 1)
                                Text(d.subtitle, style = TextStyle(fontSize = 11.sp, color = secondary()), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Thumb(d: Widgets.RecentItem, modifier: GlanceModifier) {
        val t = d.thumb
        if (t != null) Image(ImageProvider(t), d.title, modifier.cornerRadius(4.dp), contentScale = androidx.glance.layout.ContentScale.Crop)
        else Box(modifier.background(GlanceTheme.colors.surfaceVariant).cornerRadius(4.dp)) {}
    }
}

class RecentWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = RecentWidget() }

// ---- Statistik ----

class StatsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val stats = Widgets.stats(context)
        provideContent { GlanceTheme { Content(stats) } }
    }

    @Composable
    private fun Content(s: Widgets.Stats?) {
        val ctx = LocalContext.current
        val wide = LocalSize.current.width >= 250.dp
        Box(GlanceModifier.fillMaxSize().background(bg()).cornerRadius(20.dp).padding(12.dp).clickable(Widgets.open(ctx, "leafdoc://dashboard"))) {
            if (s == null) { NoAccount(); return@Box }
            Column(GlanceModifier.fillMaxSize()) {
                Header(L("Überblick"))
                Spacer(GlanceModifier.height(6.dp))
                if (wide) {
                    Row(GlanceModifier.fillMaxWidth()) {
                        Tile(Fmt.number(s.docs), L("Dokumente"), GlanceModifier.defaultWeight())
                        Tile(Fmt.number(s.inbox), L("Inbox"), GlanceModifier.defaultWeight().clickable(Widgets.open(ctx, "leafdoc://inbox")), inbox = s.inbox > 0)
                        Tile(Fmt.number(s.pages), L("Seiten"), GlanceModifier.defaultWeight())
                        Tile(Fmt.number(s.new30), L("Neu in 30 Tagen"), GlanceModifier.defaultWeight())
                    }
                } else {
                    Row(GlanceModifier.fillMaxWidth()) {
                        Tile(Fmt.number(s.docs), L("Dokumente"), GlanceModifier.defaultWeight())
                        Tile(Fmt.number(s.inbox), L("Inbox"), GlanceModifier.defaultWeight().clickable(Widgets.open(ctx, "leafdoc://inbox")), inbox = s.inbox > 0)
                    }
                    Row(GlanceModifier.fillMaxWidth()) {
                        Tile(Fmt.number(s.new30), L("Neu in 30 Tagen"), GlanceModifier.defaultWeight())
                        Tile(Fmt.number(s.pages), L("Seiten"), GlanceModifier.defaultWeight())
                    }
                }
            }
        }
    }

    @Composable
    private fun Tile(value: String, label: String, modifier: GlanceModifier, inbox: Boolean = false) {
        Column(modifier.padding(vertical = 3.dp)) {
            Text(value, style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (inbox) ColorProvider(Color(0xFF0A84FF)) else fg()), maxLines = 1)
            Text(label, style = TextStyle(fontSize = 11.sp, color = secondary()), maxLines = 1)
        }
    }
}

class StatsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = StatsWidget() }
