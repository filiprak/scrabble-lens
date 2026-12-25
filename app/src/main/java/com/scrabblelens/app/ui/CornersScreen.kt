package com.scrabblelens.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.scrabblelens.app.R
import com.scrabblelens.app.vision.Homography
import com.scrabblelens.app.vision.Point

/** The fallback when the board isn't found: the user drags the four corners of the grid. */
@Composable
fun CornersScreen(
    photo: Bitmap,
    corners: List<Point>,
    busy: Boolean,
    onMove: (Int, Point) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val image = remember(photo) { photo.asImageBitmap() }
    val current by rememberUpdatedState(corners)
    val move by rememberUpdatedState(onMove)
    Scaffold(topBar = { TopBar(stringResource(R.string.corners_title), onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.corners_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Canvas(
                    Modifier.fillMaxSize().pointerInput(photo) {
                        val fit = Fit(size.width.toFloat(), size.height.toFloat(), photo)
                        var active = -1
                        detectDragGestures(
                            onDragStart = { at ->
                                active = current.indices.minBy { (fit.toScreen(current[it]) - at).getDistance() }
                            },
                        ) { change, drag ->
                            change.consume()
                            if (active >= 0) {
                                move(active, fit.toPhoto(fit.toScreen(current[active]) + drag, photo))
                            }
                        }
                    }
                ) {
                    val fit = Fit(size.width, size.height, photo)
                    drawImage(
                        image,
                        dstOffset = IntOffset(fit.left.toInt(), fit.top.toInt()),
                        dstSize = IntSize((photo.width * fit.scale).toInt(), (photo.height * fit.scale).toInt()),
                    )
                    val unit = listOf(Point(0.0, 0.0), Point(15.0, 0.0), Point(15.0, 15.0), Point(0.0, 15.0))
                    Homography.fromPoints(unit, corners)?.let { grid ->
                        for (i in 0..15) {
                            val t = i.toDouble()
                            val color = Color(0xFFFF4D6D)
                            drawLine(color, fit.toScreen(grid.map(t, 0.0)), fit.toScreen(grid.map(t, 15.0)), 1.dp.toPx())
                            drawLine(color, fit.toScreen(grid.map(0.0, t)), fit.toScreen(grid.map(15.0, t)), 1.dp.toPx())
                        }
                    }
                    for (corner in corners) {
                        val at = fit.toScreen(corner)
                        drawCircle(Color.White, 14.dp.toPx(), at, style = Stroke(3.dp.toPx()))
                        drawCircle(Color(0xFFFF4D6D), 3.dp.toPx(), at)
                    }
                }
            }
            Button(onClick = onDone, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (busy) R.string.reading_board else R.string.corners_done))
            }
        }
    }
}

/** The photo scaled to fit and centered in the canvas. */
private class Fit(width: Float, height: Float, photo: Bitmap) {
    val scale = minOf(width / photo.width, height / photo.height)
    val left = (width - photo.width * scale) / 2
    val top = (height - photo.height * scale) / 2

    fun toScreen(p: Point) = Offset(left + p.x.toFloat() * scale, top + p.y.toFloat() * scale)

    fun toPhoto(at: Offset, photo: Bitmap) = Point(
        ((at.x - left) / scale).toDouble().coerceIn(0.0, photo.width.toDouble()),
        ((at.y - top) / scale).toDouble().coerceIn(0.0, photo.height.toDouble()),
    )
}
