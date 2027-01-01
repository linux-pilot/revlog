package com.revlog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.revlog.app.R
import java.io.File

private const val MAX_ZOOM = 6f
private const val TAP_ZOOM = 2.5f

/** A bill, large. Pinch or double tap to read the small print. */
@Composable
fun PhotoViewer(file: File, onClose: () -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    /** Keeps the point under [at] where it is, and the photo on the screen. */
    fun zoomTo(target: Float, at: Offset, drag: Offset, area: IntSize) {
        val new = target.coerceIn(1f, MAX_ZOOM)
        val middle = Offset(area.width / 2f, area.height / 2f)
        val moved = (at - middle) - (at - middle - pan) * (new / zoom) + drag
        val limit = area.toSize() * ((new - 1) / 2)
        zoom = new
        pan = Offset(moved.x.coerceIn(-limit.width, limit.width), moved.y.coerceIn(-limit.height, limit.height))
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) { detectTransformGestures { at, drag, change, _ -> zoomTo(zoom * change, at, drag, size) } }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { zoomTo(if (zoom > 1f) 1f else TAP_ZOOM, it, Offset.Zero, size) }) },
    ) {
        AsyncImage(
            // At full size, because the default is only as sharp as the screen.
            ImageRequest.Builder(LocalContext.current).data(file).size(Size.ORIGINAL).build(), "Bill photo, large",
            Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y },
            contentScale = ContentScale.Fit,
        )
        FilledTonalIconButton(onClose, Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(12.dp)) {
            Icon(painterResource(R.drawable.ic_close), "Close photo")
        }
    }
}
