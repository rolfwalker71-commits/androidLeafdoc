package ch.rolfwalker.leafdoc.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.ui.Hue
import ch.rolfwalker.leafdoc.ui.Tok
import ch.rolfwalker.leafdoc.ui.mix

// Hand-drawn illustrations for the introduction and empty states. All vector, colors from `Hue`.

enum class IllustrationKind(val hue: Hue) {
    WELCOME(Hue.DOCUMENTS), OFFLINE(Hue.OFFLINE), SCAN(Hue.SCAN), SUGGEST(Hue.SPOTLIGHT), SHORTCUTS(Hue.SHORTCUTS),
    CONNECT(Hue.DOCUMENTS), INBOX_ZERO(Hue.INBOX), NO_SELECTION(Hue.DOCUMENTS)
}

/** A sheet of paper with header, text lines and dog-ear */
@Composable
private fun PaperSheet(width: Dp, accent: Color, lines: Int, modifier: Modifier = Modifier) {
    val bg = Tok.card
    val line = Tok.secondary.copy(alpha = 0.22f)
    Box(modifier.width(width).height(width * 1.32f).shadow(width * 0.07f, RoundedCornerShape(width * 0.08f)).clip(RoundedCornerShape(width * 0.08f)).background(bg)) {
        Column(Modifier.padding(start = width * 0.13f, top = width * 0.17f), verticalArrangement = Arrangement.spacedBy(width * 0.065f)) {
            Box(Modifier.width(width * 0.46f).height(width * 0.075f).clip(CircleShape).background(accent))
            repeat(lines) { i -> Box(Modifier.width(width * (if (i % 2 == 0) 0.74f else 0.56f)).height(width * 0.045f).clip(CircleShape).background(line)) }
        }
        Canvas(Modifier.fillMaxSize()) {
            val s = size.width * 0.26f
            drawPath(Path().apply { moveTo(size.width - s, 0f); lineTo(size.width, s); lineTo(size.width - s, s); close() }, accent.copy(alpha = 0.28f))
        }
    }
}

@Composable
private fun Badge(icon: ImageVector, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).shadow(8.dp, CircleShape, ambientColor = color, spotColor = color).clip(CircleShape)
        .background(Brush.verticalGradient(listOf(color.mix(Color.White, 0.15f), color))), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
private fun IlluChip(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1,
        modifier = modifier.shadow(4.dp, CircleShape).clip(CircleShape).background(Tok.card).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 5.dp))
}

@Composable
private fun Tile(icon: ImageVector, color: Color) {
    Box(Modifier.size(82.dp).shadow(8.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(color.mix(Color.White, 0.15f), color))),
        contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(38.dp)) }
}

private fun Modifier.at(x: Int, y: Int) = offset(x.dp, y.dp)

/** Illustration on a 260 × 260 canvas, scaled to [size]. */
@Composable
fun Illustration(kind: IllustrationKind, size: Dp = 260.dp) {
    val c = kind.hue.color
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(260.dp).scale(size / 260.dp), contentAlignment = Alignment.Center) {
            // soft colored background
            Box(Modifier.size(260.dp).clip(CircleShape).background(c.copy(alpha = 0.14f)))
            Box(Modifier.size(260.dp).clip(CircleShape).background(Brush.radialGradient(listOf(c.copy(alpha = 0.22f), Color.Transparent), center = Offset(40f, 40f), radius = 500f)))
            when (kind) {
                IllustrationKind.WELCOME -> {
                    PaperSheet(104.dp, Hue.TAGS.color, 3, Modifier.at(-52, 14).rotate(-14f))
                    PaperSheet(104.dp, Hue.CORRESPONDENTS.color, 3, Modifier.at(52, 18).rotate(13f))
                    PaperSheet(118.dp, c, 5, Modifier.at(0, -4))
                    Badge(Icons.Filled.Eco, c, 58.dp, Modifier.at(62, -88))
                }
                IllustrationKind.OFFLINE -> {
                    PaperSheet(116.dp, c, 4, Modifier.at(0, 10))
                    Badge(Icons.Filled.CloudOff, Tok.gray, 60.dp, Modifier.at(-78, -78))
                    Badge(Icons.Filled.ArrowDownward, Hue.DOCUMENTS.color, 42.dp, Modifier.at(70, -62))
                    Badge(Icons.Filled.Check, Hue.DOCUMENTS.color, 36.dp, Modifier.at(62, 84))
                    IlluChip(L("129 von 129 offline"), c, Modifier.at(-30, 100))
                }
                IllustrationKind.SCAN -> {
                    PaperSheet(118.dp, Tok.gray, 5, Modifier.at(0, 6))
                    Canvas(Modifier.size(200.dp, 220.dp).at(0, 8)) {
                        val l = 26.dp.toPx(); val w = 5.dp.toPx(); val st = Stroke(w, cap = StrokeCap.Round)
                        val (x0, y0, x1, y1) = listOf(20f, 10f, drawContext.size.width - 20f, drawContext.size.height - 10f)
                        drawPath(Path().apply { moveTo(x0, y0 + l); lineTo(x0, y0); lineTo(x0 + l, y0) }, c, style = st)
                        drawPath(Path().apply { moveTo(x1 - l, y0); lineTo(x1, y0); lineTo(x1, y0 + l) }, c, style = st)
                        drawPath(Path().apply { moveTo(x1, y1 - l); lineTo(x1, y1); lineTo(x1 - l, y1) }, c, style = st)
                        drawPath(Path().apply { moveTo(x0 + l, y1); lineTo(x0, y1); lineTo(x0, y1 - l) }, c, style = st)
                    }
                    Box(Modifier.at(0, 12).width(160.dp).height(5.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(c.copy(alpha = 0f), c, c.copy(alpha = 0f)))))
                    Badge(Icons.Filled.IosShare, Hue.INBOX.color, 50.dp, Modifier.at(82, 84))
                }
                IllustrationKind.SUGGEST -> {
                    PaperSheet(112.dp, c, 4, Modifier.at(-18, 6))
                    IlluChip("Alpentel AG", Hue.CORRESPONDENTS.color, Modifier.at(62, -64))
                    IlluChip(L("Rechnung"), Hue.TYPES.color, Modifier.at(72, -22))
                    IlluChip("CHF 89.90", Hue.DOCUMENTS.color, Modifier.at(66, 22))
                    IlluChip(L("Frist 21.10."), Hue.WARNING.color, Modifier.at(58, 66))
                    Icon(Icons.Filled.AutoAwesome, null, tint = c, modifier = Modifier.size(38.dp).at(-78, -78))
                }
                IllustrationKind.SHORTCUTS -> {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Tile(Icons.Filled.Mic, Hue.TASKS.color); Tile(Icons.Filled.Search, Hue.SPOTLIGHT.color) }
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Tile(Icons.Filled.Inbox, Hue.INBOX.color); Tile(Icons.Filled.DocumentScanner, Hue.SCAN.color) }
                    }
                    IlluChip("leafdoc://inbox", c, Modifier.at(0, 108))
                    Badge(Icons.Filled.AutoFixHigh, c, 46.dp, Modifier.at(78, -92))
                }
                IllustrationKind.CONNECT -> {
                    Box(Modifier.at(-62, 20).width(84.dp).height(150.dp).shadow(8.dp, RoundedCornerShape(26.dp)).clip(RoundedCornerShape(26.dp)).background(Tok.card), contentAlignment = Alignment.Center) {
                        PaperSheet(52.dp, c, 2)
                    }
                    Badge(Icons.Filled.Dns, Tok.gray, 74.dp, Modifier.at(62, -30))
                    Icon(Icons.Filled.SwapHoriz, null, tint = c, modifier = Modifier.size(32.dp).at(0, -4))
                    IlluChip("https://paperless.example.ch", c, Modifier.at(0, 96))
                }
                IllustrationKind.INBOX_ZERO -> {
                    Icon(Icons.Filled.Inbox, null, tint = c, modifier = Modifier.size(130.dp).at(0, 24))
                    Badge(Icons.Filled.Check, Hue.DOCUMENTS.color, 64.dp, Modifier.at(40, -56))
                    Icon(Icons.Filled.AutoAwesome, null, tint = c.copy(alpha = 0.6f), modifier = Modifier.size(22.dp).at(-64, -64))
                }
                IllustrationKind.NO_SELECTION -> {
                    PaperSheet(96.dp, Tok.gray, 3, Modifier.at(-34, 6).rotate(-9f))
                    PaperSheet(100.dp, c, 4, Modifier.at(30, 2).rotate(7f))
                    Badge(Icons.Filled.TouchApp, c, 56.dp, Modifier.at(54, 70))
                }
            }
        }
    }
}
