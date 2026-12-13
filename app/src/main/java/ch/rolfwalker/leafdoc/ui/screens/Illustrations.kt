package ch.rolfwalker.leafdoc.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ch.rolfwalker.leafdoc.R
import ch.rolfwalker.leafdoc.ui.Hue

/** Pictures for the introduction, empty states and info cards (res/drawable-nodpi/ill_*). */
enum class IllustrationKind(val hue: Hue, @DrawableRes val image: Int) {
    WELCOME(Hue.DOCUMENTS, R.drawable.ill_docs), OFFLINE(Hue.OFFLINE, R.drawable.ill_offline), SCAN(Hue.SCAN, R.drawable.ill_scan),
    SUGGEST(Hue.SPOTLIGHT, R.drawable.ill_suggest), SHORTCUTS(Hue.SHORTCUTS, R.drawable.ill_shortcuts),
    CONNECT(Hue.DOCUMENTS, R.drawable.ill_connect), INBOX_ZERO(Hue.INBOX, R.drawable.ill_done), NO_SELECTION(Hue.DOCUMENTS, R.drawable.ill_pick)
}

@Composable
fun Illustration(kind: IllustrationKind, size: Dp = 260.dp) {
    Image(painterResource(kind.image), null, Modifier.size(size))
}
