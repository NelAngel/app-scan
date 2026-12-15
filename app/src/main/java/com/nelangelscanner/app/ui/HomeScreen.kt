package com.nelangelscanner.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeScreen(
    documentCount: Int,
    onScanDocument: () -> Unit,
    onScanId: () -> Unit,
    onImages: () -> Unit,
    onDocuments: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(22.dp)
    ) {
        Text("NELANGEL", color = Palette.Orange, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
        Text("Scanner", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("Tus documentos, digitalizados.", color = Palette.Muted, fontSize = 14.sp)

        Spacer(Modifier.height(28.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onScanDocument),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Palette.Orange)
        ) {
            Row(
                modifier = Modifier.padding(22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ESCÁNER DOCUMENTAL", color = Palette.Ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Digitaliza tus documentos\ncon tu cámara.",
                        color = Palette.Ink,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Detección de bordes y captura 100 % local", color = Palette.Ink.copy(alpha = 0.75f), fontSize = 13.sp)
                }
                Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = Palette.Ink, modifier = Modifier.size(44.dp))
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("HERRAMIENTAS", color = Palette.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(12.dp))

        ToolCard(Icons.Default.Description, "Escanear documento", "Capturar hojas y documentos", onScanDocument)
        Spacer(Modifier.height(10.dp))
        ToolCard(Icons.Default.Badge, "Escanear DNI", "Anverso y reverso en una sola hoja A4", onScanId)
        Spacer(Modifier.height(10.dp))
        ToolCard(Icons.Default.PictureAsPdf, "Imágenes a PDF", "Convertir fotos de la galería en un PDF", onImages)
        Spacer(Modifier.height(10.dp))
        ToolCard(
            Icons.Default.Folder,
            "Mis documentos",
            if (documentCount == 0) "Aún no hay archivos guardados" else "$documentCount archivo(s) guardado(s)",
            onDocuments
        )

        Spacer(Modifier.height(28.dp))
        Text(
            "FUNCIONAMIENTO LOCAL · SIN INTERNET",
            modifier = Modifier.align(Alignment.CenterHorizontally),
            color = Palette.Muted,
            fontSize = 10.sp,
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun ToolCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Palette.Panel)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .background(Palette.Orange.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Palette.Orange)
        }
        Column {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, color = Palette.Muted, fontSize = 12.sp)
        }
    }
}
