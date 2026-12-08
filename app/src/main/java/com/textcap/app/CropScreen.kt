@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.textcap.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

object ImageUtils {
    /** Loads an image the right way up (EXIF rotation applied), at most ~3200 px on the long side. */
    suspend fun load(ctx: Context, uri: Uri, maxSide: Int = 3200): Bitmap = withContext(Dispatchers.IO) {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val longest = maxOf(w, h)
            if (longest > maxSide) {
                val s = maxSide.toFloat() / longest
                decoder.setTargetSize((w * s).roundToInt().coerceAtLeast(1), (h * s).roundToInt().coerceAtLeast(1))
            }
        }
    }

    fun rotate(b: Bitmap, degrees: Float): Bitmap =
        Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(degrees) }, true)
}

/**
 * Full-screen crop step. Drag the corners (or the middle to move) and tap "Crop & read".
 * @param crop normalised crop rectangle (0..1) is converted to pixels on confirm.
 */
@Composable
fun CropScreen(
    bitmap: Bitmap?,
    position: Int,
    total: Int,
    onCropped: (Bitmap) -> Unit,
    onUseAllAsIs: () -> Unit,
    onCancel: () -> Unit,
    layoutMode: LayoutMode = LayoutMode.Paragraphs,
    onLayoutMode: (LayoutMode) -> Unit = {},
) {
    var bmp by remember(bitmap) { mutableStateOf(bitmap) }
    // crop rectangle as fractions of the image: left, top, right, bottom
    var l by remember(bitmap) { mutableStateOf(0.04f) }
    var t by remember(bitmap) { mutableStateOf(0.04f) }
    var r by remember(bitmap) { mutableStateOf(0.96f) }
    var b by remember(bitmap) { mutableStateOf(0.96f) }
    var handle by remember { mutableIntStateOf(-1) } // 0..3 corners, 4 = move, 5..8 = edges
    val touch = with(LocalDensity.current) { 36.dp.toPx() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(Icons.Outlined.Close, "Cancel", tint = Color.White) }
            Text(
                if (total > 1) "Crop image $position of $total" else "Crop image",
                color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
                bmp = bmp?.let { ImageUtils.rotate(it, 90f) }
                l = 0.04f; t = 0.04f; r = 0.96f; b = 0.96f
            }) { Icon(Icons.Outlined.RotateRight, "Rotate", tint = Color.White) }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            val image = bmp
            if (image == null) {
                CircularProgressIndicator()
            } else {
                val img = remember(image) { image.asImageBitmap() }
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(image) {
                            detectDragGestures(
                                onDragStart = { p ->
                                    val d = displayRect(size.width.toFloat(), size.height.toFloat(), image)
                                    val cx = floatArrayOf(l, r, l, r)
                                    val cy = floatArrayOf(t, t, b, b)
                                    handle = -1
                                    var best = touch * 1.4f
                                    for (i in 0..3) {
                                        val dist = hypot(p.x - (d.left + cx[i] * d.width), p.y - (d.top + cy[i] * d.height))
                                        if (dist < best) { best = dist; handle = i }
                                    }
                                    if (handle < 0) {
                                        val x = (p.x - d.left) / d.width
                                        val y = (p.y - d.top) / d.height
                                        val tx = touch / d.width
                                        val ty = touch / d.height
                                        handle = when {
                                            abs(x - l) < tx && y in t..b -> 5
                                            abs(x - r) < tx && y in t..b -> 6
                                            abs(y - t) < ty && x in l..r -> 7
                                            abs(y - b) < ty && x in l..r -> 8
                                            x in l..r && y in t..b -> 4
                                            else -> -1
                                        }
                                    }
                                },
                                onDragEnd = { handle = -1 },
                                onDragCancel = { handle = -1 },
                                onDrag = { change, delta ->
                                    change.consume()
                                    val d = displayRect(size.width.toFloat(), size.height.toFloat(), image)
                                    val dx = delta.x / d.width
                                    val dy = delta.y / d.height
                                    val min = 0.06f
                                    when (handle) {
                                        0 -> { l = (l + dx).coerceIn(0f, r - min); t = (t + dy).coerceIn(0f, b - min) }
                                        1 -> { r = (r + dx).coerceIn(l + min, 1f); t = (t + dy).coerceIn(0f, b - min) }
                                        2 -> { l = (l + dx).coerceIn(0f, r - min); b = (b + dy).coerceIn(t + min, 1f) }
                                        3 -> { r = (r + dx).coerceIn(l + min, 1f); b = (b + dy).coerceIn(t + min, 1f) }
                                        5 -> l = (l + dx).coerceIn(0f, r - min)
                                        6 -> r = (r + dx).coerceIn(l + min, 1f)
                                        7 -> t = (t + dy).coerceIn(0f, b - min)
                                        8 -> b = (b + dy).coerceIn(t + min, 1f)
                                        4 -> {
                                            val w = r - l
                                            val h = b - t
                                            val nl = (l + dx).coerceIn(0f, 1f - w)
                                            val nt = (t + dy).coerceIn(0f, 1f - h)
                                            l = nl; r = nl + w; t = nt; b = nt + h
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    val d = displayRect(size.width, size.height, image)
                    drawImage(
                        img,
                        dstOffset = IntOffset(d.left.roundToInt(), d.top.roundToInt()),
                        dstSize = IntSize(d.width.roundToInt(), d.height.roundToInt())
                    )
                    val c = Rect(d.left + l * d.width, d.top + t * d.height, d.left + r * d.width, d.top + b * d.height)
                    val shade = Color.Black.copy(alpha = 0.55f)
                    drawRect(shade, Offset(d.left, d.top), Size(d.width, c.top - d.top))
                    drawRect(shade, Offset(d.left, c.bottom), Size(d.width, d.bottom - c.bottom))
                    drawRect(shade, Offset(d.left, c.top), Size(c.left - d.left, c.height))
                    drawRect(shade, Offset(c.right, c.top), Size(d.right - c.right, c.height))
                    drawRect(Color.White, c.topLeft, c.size, style = Stroke(2.dp.toPx()))
                    // thirds grid
                    for (i in 1..2) {
                        val gx = c.left + c.width * i / 3
                        val gy = c.top + c.height * i / 3
                        drawLine(Color.White.copy(alpha = 0.35f), Offset(gx, c.top), Offset(gx, c.bottom))
                        drawLine(Color.White.copy(alpha = 0.35f), Offset(c.left, gy), Offset(c.right, gy))
                    }
                    listOf(c.topLeft, c.topRight, c.bottomLeft, c.bottomRight).forEach {
                        drawCircle(Color.White, radius = 9.dp.toPx(), center = it)
                    }
                }
            }
        }

        Text(
            "Drag the corners or edges around the text you need",
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        // How the text should be arranged
        Row(
            Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LayoutMode.entries.forEach { m ->
                FilterChip(
                    selected = layoutMode == m,
                    onClick = { onLayoutMode(m) },
                    label = { Text(m.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        labelColor = Color.White.copy(alpha = 0.8f),
                        selectedLabelColor = Color.Black,
                        selectedContainerColor = Color.White,
                    ),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = { bmp?.let(onCropped) },
                enabled = bmp != null,
                modifier = Modifier.weight(1f).height(52.dp)
            ) { Text("Full image", color = Color.White) }
            Button(
                onClick = {
                    val image = bmp ?: return@Button
                    val x = (l * image.width).roundToInt().coerceIn(0, image.width - 1)
                    val y = (t * image.height).roundToInt().coerceIn(0, image.height - 1)
                    val w = ((r - l) * image.width).roundToInt().coerceIn(1, image.width - x)
                    val h = ((b - t) * image.height).roundToInt().coerceIn(1, image.height - y)
                    onCropped(Bitmap.createBitmap(image, x, y, w, h))
                },
                enabled = bmp != null,
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                Icon(Icons.Outlined.Crop, null)
                Spacer(Modifier.width(8.dp))
                Text("Crop & read")
            }
        }
        if (total > 1) TextButton(
            onClick = onUseAllAsIs,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) { Text("Read all remaining images without cropping", color = Color.White) }
    }
}

/** Where the image sits inside the canvas when scaled to fit. */
private fun displayRect(w: Float, h: Float, image: Bitmap): Rect {
    val s = minOf(w / image.width, h / image.height)
    val dw = image.width * s
    val dh = image.height * s
    val left = (w - dw) / 2
    val top = (h - dh) / 2
    return Rect(left, top, left + dw, top + dh)
}
