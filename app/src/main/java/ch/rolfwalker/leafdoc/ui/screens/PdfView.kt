package ch.rolfwalker.leafdoc.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import ch.rolfwalker.leafdoc.store.Pdf
import ch.rolfwalker.leafdoc.ui.Tok
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Continuous vertical PDF view (PDFView on iOS): pages rendered with PdfRenderer, pinch to zoom, double tap to reset. */
@Composable
fun PdfView(file: File, token: String, modifier: Modifier = Modifier, onTap: (() -> Unit)? = null) {
    val pages by produceState(0, file, token) { value = withContext(Dispatchers.IO) { Pdf.pageCount(file) } }
    var scale by remember(token) { mutableFloatStateOf(1f) }
    var offset by remember(token) { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }
    BoxWithConstraints(modifier.fillMaxSize().background(Tok.fill)) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }.toInt().coerceIn(400, 1600)
        LazyColumn(
            Modifier.fillMaxSize()
                .pointerInput(token) { detectTapGestures(onTap = { onTap?.invoke() }, onDoubleTap = { scale = if (scale > 1f) 1f else 2.5f; offset = Offset.Zero }) }
                .transformable(state, canPan = { scale > 1f })
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(pages) { i -> PdfPage(file, i, widthPx, token) }
        }
    }
}

@Composable
private fun PdfPage(file: File, index: Int, width: Int, token: String) {
    val bmp by produceState<Bitmap?>(null, file, index, token, width) { value = withContext(Dispatchers.IO) { Pdf.render(file, index, width) } }
    val b = bmp
    if (b == null) Box(Modifier.fillMaxWidth().aspectRatio(0.707f).background(Color.White), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    else Image(b.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(b.width.toFloat() / b.height), contentScale = ContentScale.Fit)
}
