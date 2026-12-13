package ch.rolfwalker.leafdoc.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext
import ch.rolfwalker.leafdoc.core.Prefs
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colors of the Material You scheme under the names the screens use, plus one fixed color per topic. */
@Immutable
data class Tokens(
    val dark: Boolean,
    /** page background (surface) */
    val background: Color,
    /** cards and grouped list rows */
    val card: Color,
    val label: Color,
    val secondary: Color,
    val tertiary: Color,
    val separator: Color,
    val fill: Color,
    val accent: Color,
    val orange: Color, val blue: Color, val red: Color, val purple: Color, val teal: Color, val green: Color,
    val indigo: Color, val mint: Color, val cyan: Color, val pink: Color, val yellow: Color, val gray: Color, val brown: Color,
)

/** Fallback palette in Paperless green, for devices without dynamic color (Android 11 and older) or when switched off. */
private val LeafLight = lightColorScheme(
    primary = Color(0xFF2B6A3F), onPrimary = Color.White, primaryContainer = Color(0xFFAFF2BC), onPrimaryContainer = Color(0xFF00210C),
    secondary = Color(0xFF506352), onSecondary = Color.White, secondaryContainer = Color(0xFFD3E8D2), onSecondaryContainer = Color(0xFF0E1F12),
    tertiary = Color(0xFF3A656E), onTertiary = Color.White, tertiaryContainer = Color(0xFFBDEAF5), onTertiaryContainer = Color(0xFF001F25),
    background = Color(0xFFF6FBF3), onBackground = Color(0xFF181D18), surface = Color(0xFFF6FBF3), onSurface = Color(0xFF181D18),
    surfaceVariant = Color(0xFFDDE5DA), onSurfaceVariant = Color(0xFF414941), outline = Color(0xFF727970), outlineVariant = Color(0xFFC1C9BF),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF0F5ED), surfaceContainer = Color(0xFFEBEFE7),
    surfaceContainerHigh = Color(0xFFE5EAE2), surfaceContainerHighest = Color(0xFFDFE4DC),
)

private val LeafDark = darkColorScheme(
    primary = Color(0xFF94D5A2), onPrimary = Color(0xFF003919), primaryContainer = Color(0xFF0E5129), onPrimaryContainer = Color(0xFFAFF2BC),
    secondary = Color(0xFFB7CCB7), onSecondary = Color(0xFF233426), secondaryContainer = Color(0xFF394B3B), onSecondaryContainer = Color(0xFFD3E8D2),
    tertiary = Color(0xFFA2CED9), onTertiary = Color(0xFF01363F), tertiaryContainer = Color(0xFF204D56), onTertiaryContainer = Color(0xFFBDEAF5),
    background = Color(0xFF101510), onBackground = Color(0xFFDFE4DC), surface = Color(0xFF101510), onSurface = Color(0xFFDFE4DC),
    surfaceVariant = Color(0xFF414941), onSurfaceVariant = Color(0xFFC1C9BF), outline = Color(0xFF8B938A), outlineVariant = Color(0xFF414941),
    surfaceContainerLowest = Color(0xFF0B0F0B), surfaceContainerLow = Color(0xFF181D18), surfaceContainer = Color(0xFF1C211C),
    surfaceContainerHigh = Color(0xFF262B26), surfaceContainerHighest = Color(0xFF313631),
)

private fun tokens(s: ColorScheme, dark: Boolean): Tokens {
    fun c(light: Long, night: Long) = Color(if (dark) night else light)
    return Tokens(
        dark = dark,
        background = s.surface, card = s.surfaceContainer, label = s.onSurface, secondary = s.onSurfaceVariant,
        tertiary = s.outline.copy(alpha = 0.7f), separator = s.outlineVariant, fill = s.surfaceContainerHighest, accent = s.primary,
        orange = c(0xFFC76A00, 0xFFFFB868), blue = c(0xFF2F6BB0, 0xFFA5C8FF), red = s.error, purple = c(0xFF7D52B3, 0xFFD6BAFF),
        teal = c(0xFF17788A, 0xFF7FD3E3), green = c(0xFF2E8B50, 0xFF7FDB9B), indigo = c(0xFF4C55B8, 0xFFBEC2FF), mint = c(0xFF007F78, 0xFF6FE0D6),
        cyan = c(0xFF1F7FAE, 0xFF8CD0F5), pink = c(0xFFB93A66, 0xFFFFB1C5), yellow = c(0xFFD99A00, 0xFFF5C451), gray = c(0xFF6F7570, 0xFFA9B0A9), brown = c(0xFF8A6A45, 0xFFD9BC95),
    )
}

val LocalTok = staticCompositionLocalOf { tokens(LeafLight, false) }
val Tok: Tokens @Composable get() = LocalTok.current

/** Preference key: true keeps the green Leafdoc palette instead of the wallpaper colors. */
const val STATIC_COLORS = "staticColors"

@Composable
fun LeafdocTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val dynamic = Build.VERSION.SDK_INT >= 31 && Prefs.revision >= 0 && !Prefs.bool(STATIC_COLORS)
    val context = LocalContext.current
    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> LeafDark
        else -> LeafLight
    }
    CompositionLocalProvider(LocalTok provides tokens(scheme, dark)) { MaterialTheme(colorScheme = scheme, content = content) }
}

/**
 * Color concept: green (accent) stands for actions and selection. Every topic has a fixed color that appears the same everywhere:
 * sidebar, «Mehr» list, dashboard, search and settings.
 */
enum class Hue {
    DOCUMENTS, INBOX, FAVORITES, RECENT, OFFLINE, SAVED_VIEWS, DASHBOARD,
    TAGS, CORRESPONDENTS, TYPES, PATHS, FIELDS,
    TASKS, TRASH, SHORTCUTS, ACCOUNT, SECURITY, WARNING, SPOTLIGHT, SCAN, SEARCH;

    val color: Color
        @Composable get() = when (this) {
            DOCUMENTS -> Color(0xFF1F9E57)
            INBOX -> Tok.blue
            FAVORITES -> Color(0xFFF5B31A)
            RECENT -> Tok.teal
            OFFLINE -> Tok.cyan
            SAVED_VIEWS, DASHBOARD -> Tok.indigo
            TAGS -> Tok.purple
            CORRESPONDENTS -> Tok.orange
            TYPES -> Tok.pink
            PATHS -> Tok.brown
            FIELDS -> Tok.mint
            TASKS -> Tok.red
            TRASH, ACCOUNT -> Tok.gray
            SEARCH, SPOTLIGHT -> Color(0xFF8C66F2)
            SHORTCUTS -> Color(0xFF4F5CF2)
            SECURITY -> Tok.green
            WARNING -> Tok.orange
            SCAN -> Color(0xFFF56B33)
        }
}

/** Readable text color on this background. */
val Color.readableForeground: Color
    get() = if (0.299 * red + 0.587 * green + 0.114 * blue > 0.6) Color.Black.copy(alpha = 0.85f) else Color.White

/** Mix like `Color.mix(with:by:)` on iOS. */
fun Color.mix(other: Color, by: Float): Color = Color(
    red + (other.red - red) * by, green + (other.green - green) * by, blue + (other.blue - blue) * by, alpha,
)
