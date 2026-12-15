package com.nelangelscanner.app.ui

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nelangelscanner.app.ScannerViewModel
import com.nelangelscanner.app.data.StoredDoc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Composable
fun DocumentsScreen(vm: ScannerViewModel) {
    val context = LocalContext.current
    var renameTarget by remember { mutableStateOf<StoredDoc?>(null) }
    var deleteTarget by remember { mutableStateOf<StoredDoc?>(null) }

    fun open(doc: StoredDoc) {
        if (!context.openPdf(vm.store.uriFor(doc.file))) {
            Toast.makeText(context, "No hay ninguna app para abrir PDF", Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(title = "Mis documentos", onBack = { vm.back() })

        if (vm.documents.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "Todavía no has guardado ningún PDF.\nLos documentos se guardan solo en tu dispositivo.",
                    color = Palette.Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(32.dp)
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(vm.documents, key = { it.file.absolutePath }) { doc ->
                    DocRow(
                        doc = doc,
                        vm = vm,
                        onOpen = { open(doc) },
                        onShare = { context.sharePdf(vm.store.uriFor(doc.file), doc.name) },
                        onRename = { renameTarget = doc },
                        onDelete = { deleteTarget = doc }
                    )
                }
            }
        }
    }

    renameTarget?.let { doc ->
        var name by remember(doc) { mutableStateOf(doc.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Renombrar") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = { vm.renameDocument(doc, name); renameTarget = null }) {
                    Text("Guardar", color = Palette.Orange, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancelar", color = Palette.Muted) } }
        )
    }

    deleteTarget?.let { doc ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("¿Eliminar documento?") },
            text = { Text("«${doc.name}» se borrará de este dispositivo y no se puede recuperar.") },
            confirmButton = {
                TextButton(onClick = { vm.deleteDocument(doc); deleteTarget = null }) {
                    Text("Eliminar", color = Palette.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancelar", color = Palette.Muted) } }
        )
    }
}

@Composable
private fun DocRow(
    doc: StoredDoc,
    vm: ScannerViewModel,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val thumb by produceState<ImageBitmap?>(initialValue = null, doc.file.absolutePath, doc.modified) {
        value = withContext(Dispatchers.IO) { vm.store.thumbnail(doc.file, 180)?.asImageBitmap() }
    }
    var menu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.Panel)
            .clickable(onClick = onOpen)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(width = 56.dp, height = 76.dp).clip(RoundedCornerShape(8.dp)).background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            val image = thumb
            if (image != null) {
                Image(bitmap = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Default.Description, contentDescription = null, tint = Palette.Muted)
            }
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(doc.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${Formatter.formatShortFileSize(context, doc.sizeBytes)} · " +
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(doc.modified)),
                color = Palette.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        IconButton(onClick = onShare) {
            Icon(Icons.Default.Share, contentDescription = "Compartir", tint = Palette.Orange)
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Más opciones", tint = Color.White)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Guardar en Descargas") },
                    leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                    onClick = { menu = false; vm.exportDocument(doc) }
                )
                DropdownMenuItem(
                    text = { Text("Renombrar") },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    onClick = { menu = false; onRename() }
                )
                DropdownMenuItem(
                    text = { Text("Eliminar", color = Palette.Danger) },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Palette.Danger) },
                    onClick = { menu = false; onDelete() }
                )
            }
        }
    }
}
