package com.nelangelscanner.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nelangelscanner.app.ScannerViewModel
import com.nelangelscanner.app.scan.ImageOps
import com.nelangelscanner.app.scan.ScanMode
import com.nelangelscanner.app.scan.ScanPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReviewScreen(vm: ScannerViewModel, onAddMore: () -> Unit) {
    var showSave by remember { mutableStateOf(false) }
    val isId = vm.mode == ScanMode.ID_CARD
    val aspect = vm.aspectFor()
    val canAdd = !(isId && vm.pages.size >= 2)

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(
            title = if (isId) "Revisar DNI" else "Revisar páginas (${vm.pages.size})",
            onBack = { vm.back() }
        )

        if (vm.pages.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No hay páginas. Añade una para continuar.", color = Palette.Muted, textAlign = TextAlign.Center)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(vm.pages, key = { _, page -> page.id }) { index, page ->
                    PageCard(
                        page = page,
                        label = if (isId) (if (index == 0) "Anverso" else "Reverso") else "${index + 1}",
                        aspect = aspect,
                        canMoveLeft = index > 0,
                        canMoveRight = index < vm.pages.size - 1,
                        onOpen = { vm.openEditor(index) },
                        onLeft = { vm.movePage(index, -1) },
                        onRight = { vm.movePage(index, 1) },
                        onDelete = { vm.deletePage(index) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppButton(
                text = "Añadir",
                onClick = onAddMore,
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Add,
                enabled = canAdd,
                filled = false
            )
            AppButton(
                text = "Guardar PDF",
                onClick = { showSave = true },
                modifier = Modifier.weight(1f),
                icon = Icons.Default.PictureAsPdf,
                enabled = vm.pages.isNotEmpty()
            )
        }
    }

    if (showSave) {
        var name by remember { mutableStateOf(defaultName(vm.mode)) }
        AlertDialog(
            onDismissRequest = { showSave = false },
            title = { Text("Nombre del PDF") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton(onClick = { showSave = false; vm.savePdf(name) }) {
                    Text("Guardar", color = Palette.Accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { showSave = false }) { Text("Cancelar", color = Palette.Muted) } }
        )
    }
}

private fun defaultName(mode: ScanMode): String {
    val stamp = SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.getDefault()).format(Date())
    return when (mode) {
        ScanMode.ID_CARD -> "DNI $stamp"
        ScanMode.IMAGES -> "Imágenes $stamp"
        ScanMode.DOCUMENT -> "Escaneo $stamp"
    }
}

@Composable
private fun PageCard(
    page: ScanPage,
    label: String,
    aspect: Float?,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onOpen: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onDelete: () -> Unit
) {
    val thumb by produceState<ImageBitmap?>(initialValue = null, page) {
        value = withContext(Dispatchers.Default) {
            ImageOps.decodeFile(page.file, 900)?.let { src ->
                val out = ImageOps.render(src, page, 420, aspect)
                src.recycle()
                out.asImageBitmap()
            }
        }
    }

    Column(
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Palette.Panel)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .background(Color(0xFF1B1E24))
                .clickable(onClick = onOpen),
            contentAlignment = Alignment.Center
        ) {
            val image = thumb
            if (image == null) {
                CircularProgressIndicator(color = Palette.Accent, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            } else {
                Image(bitmap = image, contentDescription = "Página $label", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
            }
            Text(
                text = label,
                color = Palette.Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Palette.Accent)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onLeft, enabled = canMoveLeft) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Mover antes", tint = if (canMoveLeft) Color.White else Palette.PanelHigh)
            }
            IconButton(onClick = onRight, enabled = canMoveRight) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Mover después", tint = if (canMoveRight) Color.White else Palette.PanelHigh)
            }
            Box(modifier = Modifier.weight(1f))
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Eliminar página", tint = Palette.Danger)
            }
        }
    }
}
