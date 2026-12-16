package com.nelangelscanner.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nelangelscanner.app.Screen
import com.nelangelscanner.app.ScannerViewModel
import com.nelangelscanner.app.scan.Corner
import com.nelangelscanner.app.scan.ImageOps
import com.nelangelscanner.app.scan.PageFilter
import com.nelangelscanner.app.scan.ScanPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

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
                Text("Listo", color = Palette.Accent, fontWeight = FontWeight.Bold)
            }
        }

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (src == null) {
                CircularProgressIndicator(color = Palette.Accent)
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Palette.Panel, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("Recortar", selected = tab == 0, onClick = { tab = 0 })
                Chip("Filtros", selected = tab == 1, onClick = { tab = 1 })
                Chip("Ajustes", selected = tab == 2, onClick = { tab = 2 })
            }
            Box(modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(118.dp)) {
                when (tab) {
                    0 -> CropTools(
                        onDetect = { vm.redetect(index) },
                        onFull = { vm.updatePage(index) { it.copy(corners = ImageOps.FULL_CORNERS) } }
                    )
                    1 -> if (src != null) {
                        FilterStrip(src, page, aspect) { f -> vm.updatePage(index) { it.copy(filter = f) } }
                    }
                    else -> AdjustTools(page) { transform -> vm.updatePage(index, transform) }
                }
            }
        }
    }
}

@Composable
private fun CropTools(onDetect: () -> Unit, onFull: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Arrastra las esquinas hasta ajustar el borde del documento.",
            color = Palette.Muted,
            fontSize = 13.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Detectar bordes", selected = false, onClick = onDetect)
            Chip("Página completa", selected = false, onClick = onFull)
        }
    }
}

@Composable
private fun AdjustTools(page: ScanPage, onChange: ((ScanPage) -> ScanPage) -> Unit) {
    var brightness by remember(page.id, page.brightness) { mutableFloatStateOf(page.brightness.toFloat()) }
    var contrast by remember(page.id, page.contrast) { mutableFloatStateOf(page.contrast.toFloat()) }
    val colors = SliderDefaults.colors(
        thumbColor = Palette.Accent,
        activeTrackColor = Palette.Accent,
        inactiveTrackColor = Palette.PanelHigh
    )
    Column {
        AdjustRow("Brillo", brightness, colors, onChange = { brightness = it }) {
            onChange { p -> p.copy(brightness = brightness.roundToInt()) }
        }
        AdjustRow("Contraste", contrast, colors, onChange = { contrast = it }) {
            onChange { p -> p.copy(contrast = contrast.roundToInt()) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChange { it.copy(rotation = (it.rotation + 270) % 360) } }) {
                Icon(Icons.Default.RotateLeft, contentDescription = "Girar a la izquierda", tint = Color.White)
            }
            IconButton(onClick = { onChange { it.copy(rotation = (it.rotation + 90) % 360) } }) {
                Icon(Icons.Default.RotateRight, contentDescription = "Girar a la derecha", tint = Color.White)
            }
            Box(modifier = Modifier.weight(1f))
            Text(
                "Restablecer",
                color = Palette.Accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onChange { it.copy(brightness = 0, contrast = 0) } }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun AdjustRow(
    label: String,
    value: Float,
    colors: androidx.compose.material3.SliderColors,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(36.dp)) {
        Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.width(78.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = -50f..50f,
            colors = colors,
            modifier = Modifier.weight(1f)
        )
        Text(value.roundToInt().toString(), color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.width(32.dp))
    }
}

/** Tira de filtros con miniatura real del documento recortado. */
@Composable
private fun FilterStrip(src: Bitmap, page: ScanPage, aspect: Float?, onSelect: (PageFilter) -> Unit) {
    val thumbs by produceState<List<ImageBitmap>>(initialValue = emptyList(), src, page.corners) {
        value = withContext(Dispatchers.Default) {
            val base = ImageOps.warp(src, page.corners, 200, aspect)
            val list = PageFilter.values().map { f ->
                val out = ImageOps.applyFilter(base, f)
                val keep = if (out === base) base.copy(Bitmap.Config.ARGB_8888, false) else out
                keep.asImageBitmap()
            }
            base.recycle()
            list
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PageFilter.values().forEachIndexed { i, f ->
            val selected = page.filter == f
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onSelect(f) }
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 70.dp, height = 88.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Palette.Ink)
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) Palette.Accent else Palette.PanelHigh,
                            shape = RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val image = thumbs.getOrNull(i)
                    if (image != null) {
                        Image(
                            bitmap = image,
                            contentDescription = f.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(4.dp)
                        )
                    } else {
                        CircularProgressIndicator(color = Palette.Accent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
                Text(
                    f.label,
                    color = if (selected) Palette.Accent else Palette.Muted,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(top = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun ResultPreview(src: Bitmap, page: ScanPage, aspect: Float?) {
    val result by produceState<ImageBitmap?>(
        initialValue = null, src, page.corners, page.filter, page.rotation, page.brightness, page.contrast
    ) {
        value = withContext(Dispatchers.Default) { ImageOps.render(src, page, 1400, aspect).asImageBitmap() }
    }
    val image = result
    if (image == null) {
        CircularProgressIndicator(color = Palette.Accent)
    } else {
        Image(bitmap = image, contentDescription = "Resultado", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}

/** Imagen con cuatro esquinas arrastrables, zona exterior oscurecida y lupa al arrastrar. */
@Composable
private fun CropEditor(
    bitmap: ImageBitmap,
    corners: List<Corner>,
    onCornersChange: (List<Corner>) -> Unit,
    modifier: Modifier = Modifier
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var activeIdx by remember { mutableIntStateOf(-1) }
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
                        detectDragGestures(
                            onDragStart = { start ->
                                var bestIndex = -1
                                var bestDistance = touchRadius
                                currentCorners.forEachIndexed { i, c ->
                                    val d = (Offset(ox + c.x * dw, oy + c.y * dh) - start).getDistance()
                                    if (d <= bestDistance) { bestDistance = d; bestIndex = i }
                                }
                                activeIdx = bestIndex
                            },
                            onDragEnd = { activeIdx = -1 },
                            onDragCancel = { activeIdx = -1 },
                            onDrag = { change, _ ->
                                val target = activeIdx
                                if (target >= 0) {
                                    change.consume()
                                    val nx = ((change.position.x - ox) / dw).coerceIn(0f, 1f)
                                    val ny = ((change.position.y - oy) / dh).coerceIn(0f, 1f)
                                    currentOnChange(currentCorners.mapIndexed { i, c -> if (i == target) Corner(nx, ny) else c })
                                }
                            }
                        )
                    }
            ) {
                val pts = corners.map { Offset(ox + it.x * dw, oy + it.y * dh) }
                val quad = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 1..3) lineTo(pts[i].x, pts[i].y)
                    close()
                }
                // Oscurece lo que quedará fuera del recorte.
                val frame = Path().apply { addRect(Rect(ox, oy, ox + dw, oy + dh)) }
                drawPath(Path.combine(PathOperation.Difference, frame, quad), Color.Black.copy(alpha = 0.45f))
                drawPath(quad, Palette.Accent, style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round))
                pts.forEachIndexed { i, p ->
                    val active = i == activeIdx
                    drawCircle(Color.White, if (active) handleRadius * 1.25f else handleRadius, p)
                    drawCircle(Palette.Accent, if (active) handleRadius * 1.25f else handleRadius, p, style = Stroke(width = 3.dp.toPx()))
                }

                // Lupa: muestra ampliada la zona bajo el dedo.
                if (activeIdx in pts.indices) {
                    val c = pts[activeIdx]
                    val radius = 52.dp.toPx()
                    val margin = 12.dp.toPx()
                    val lx = if (c.x < size.width / 2f) size.width - radius - margin else radius + margin
                    val ly = radius + margin
                    val zoom = 2.5f
                    val circle = Path().apply { addOval(Rect(center = Offset(lx, ly), radius = radius)) }
                    clipPath(circle) {
                        drawRect(Color.Black, topLeft = Offset(lx - radius, ly - radius), size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2))
                        withTransform({
                            translate(lx - c.x * zoom, ly - c.y * zoom)
                            scale(zoom, zoom, pivot = Offset.Zero)
                        }) {
                            drawImage(
                                bitmap,
                                dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                                dstSize = IntSize(dw.roundToInt(), dh.roundToInt())
                            )
                        }
                    }
                    drawCircle(Color.White, radius, Offset(lx, ly), style = Stroke(width = 3.dp.toPx()))
                    drawLine(Palette.Accent, Offset(lx - 10.dp.toPx(), ly), Offset(lx + 10.dp.toPx(), ly), strokeWidth = 1.5.dp.toPx())
                    drawLine(Palette.Accent, Offset(lx, ly - 10.dp.toPx()), Offset(lx, ly + 10.dp.toPx()), strokeWidth = 1.5.dp.toPx())
                }
            }
        }
    }
}
