package com.nelangelscanner.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nelangelscanner.app.Screen
import com.nelangelscanner.app.ScannerViewModel
import com.nelangelscanner.app.scan.Corner
import com.nelangelscanner.app.scan.ImageOps
import com.nelangelscanner.app.scan.PageFilter
import com.nelangelscanner.app.scan.ScanPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

@Composable
fun EditScreen(vm: ScannerViewModel) {
    val index = vm.editIndex
    val page = vm.pages.getOrNull(index)
    if (page == null) {
        LaunchedEffect(Unit) { vm.go(Screen.REVIEW) }
        return
    }
    val aspect = vm.aspectFor()
    val source by produceState<Bitmap?>(initialValue = null, page.id) {
        value = withContext(Dispatchers.Default) { ImageOps.decodeFile(page.file, 1800) }
    }
    var tab by remember { mutableIntStateOf(0) }
    val src = source

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(title = "Página ${index + 1}", onBack = { vm.go(Screen.REVIEW) }) {
            TextButton(onClick = { vm.go(Screen.REVIEW) }) {
                Text("Listo", color = Palette.Orange, fontWeight = FontWeight.Bold)
            }
        }

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (src == null) {
                CircularProgressIndicator(color = Palette.Orange)
            } else if (tab == 0) {
                val image = remember(src) { src.asImageBitmap() }
                CropEditor(
                    bitmap = image,
                    corners = page.corners,
                    onCornersChange = { c -> vm.updatePage(index) { it.copy(corners = c) } },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ResultPreview(src, page, aspect)
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("Recortar", selected = tab == 0, onClick = { tab = 0 })
                Chip("Resultado", selected = tab == 1, onClick = { tab = 1 })
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (tab == 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("Detectar bordes", selected = false, onClick = { vm.redetect(index) })
                        Chip("Página completa", selected = false, onClick = {
                            vm.updatePage(index) { it.copy(corners = ImageOps.FULL_CORNERS) }
                        })
                    }
                } else {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PageFilter.values().forEach { f ->
                            Chip(f.label, selected = page.filter == f, onClick = { vm.updatePage(index) { it.copy(filter = f) } })
                        }
                    }
                    IconButton(onClick = { vm.updatePage(index) { it.copy(rotation = (it.rotation + 270) % 360) } }) {
                        Icon(Icons.Default.RotateLeft, contentDescription = "Girar a la izquierda", tint = Color.White)
                    }
                    IconButton(onClick = { vm.updatePage(index) { it.copy(rotation = (it.rotation + 90) % 360) } }) {
                        Icon(Icons.Default.RotateRight, contentDescription = "Girar a la derecha", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultPreview(src: Bitmap, page: ScanPage, aspect: Float?) {
    val result by produceState<ImageBitmap?>(initialValue = null, src, page.corners, page.filter, page.rotation) {
        value = withContext(Dispatchers.Default) { ImageOps.render(src, page, 1400, aspect).asImageBitmap() }
    }
    val image = result
    if (image == null) {
        CircularProgressIndicator(color = Palette.Orange)
    } else {
        Image(bitmap = image, contentDescription = "Resultado", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}

/** Imagen con un cuadrilátero de cuatro esquinas arrastrables. */
@Composable
private fun CropEditor(
    bitmap: ImageBitmap,
    corners: List<Corner>,
    onCornersChange: (List<Corner>) -> Unit,
    modifier: Modifier = Modifier
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val currentCorners by rememberUpdatedState(corners)
    val currentOnChange by rememberUpdatedState(onCornersChange)
    val density = LocalDensity.current
    val handleRadius = with(density) { 13.dp.toPx() }
    val touchRadius = with(density) { 48.dp.toPx() }

    Box(modifier = modifier.onSizeChanged { boxSize = it }) {
        Image(bitmap = bitmap, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        if (boxSize.width > 0 && boxSize.height > 0) {
            val scale = min(boxSize.width.toFloat() / bitmap.width, boxSize.height.toFloat() / bitmap.height)
            val dw = bitmap.width * scale
            val dh = bitmap.height * scale
            val ox = (boxSize.width - dw) / 2f
            val oy = (boxSize.height - dh) / 2f

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(ox, oy, dw, dh) {
                        var active = -1
                        detectDragGestures(
                            onDragStart = { start ->
                                var bestIndex = -1
                                var bestDistance = touchRadius
                                currentCorners.forEachIndexed { i, c ->
                                    val d = (Offset(ox + c.x * dw, oy + c.y * dh) - start).getDistance()
                                    if (d <= bestDistance) { bestDistance = d; bestIndex = i }
                                }
                                active = bestIndex
                            },
                            onDragEnd = { active = -1 },
                            onDragCancel = { active = -1 },
                            onDrag = { change, _ ->
                                if (active >= 0) {
                                    change.consume()
                                    val nx = ((change.position.x - ox) / dw).coerceIn(0f, 1f)
                                    val ny = ((change.position.y - oy) / dh).coerceIn(0f, 1f)
                                    val target = active
                                    currentOnChange(currentCorners.mapIndexed { i, c -> if (i == target) Corner(nx, ny) else c })
                                }
                            }
                        )
                    }
            ) {
                val pts = corners.map { Offset(ox + it.x * dw, oy + it.y * dh) }
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 1..3) lineTo(pts[i].x, pts[i].y)
                    close()
                }
                drawPath(path, Palette.Orange.copy(alpha = 0.15f))
                drawPath(path, Palette.Orange, style = Stroke(width = 2.5.dp.toPx()))
                pts.forEach {
                    drawCircle(Color.White, handleRadius, it)
                    drawCircle(Palette.Orange, handleRadius, it, style = Stroke(width = 3.dp.toPx()))
                }
            }
        }
    }
}
