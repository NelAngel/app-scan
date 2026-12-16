package com.nelangelscanner.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
        Text("Scanner", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Text("Tus documentos, digitalizados.", color = Palette.Muted, fontSize = 14.sp)

        Spacer(Modifier.height(22.dp))

        // Tarjeta principal con degradado.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFFFB02E), Palette.Orange, Color(0xFFFF7A00))))
                .clickable(onClick = onScanDocument)
                .padding(22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("ESCÁNER DOCUMENTAL", color = Palette.Ink.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
                Spacer(Modifier.height(8.dp))
                Text("Digitaliza tus\ndocumentos al instante", color = Palette.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniTag("Sin internet")
                    MiniTag("PDF")
                    MiniTag("Autodetección")
                }
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(Palette.Ink.copy(alpha = 0.14f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = Palette.Ink, modifier = Modifier.size(36.dp))
            }
        }

        Spacer(Modifier.height(26.dp))
        SectionLabel("HERRAMIENTAS")
        Spacer(Modifier.height(12.dp))

        ToolCard(Icons.Default.Description, "Escanear documento", "Hojas, contratos, facturas, apuntes", onScanDocument)
        Spacer(Modifier.height(10.dp))
        ToolCard(Icons.Default.Badge, "Escanear DNI", "Con recuadro guía · ambas caras en una hoja A4", onScanId)
        Spacer(Modifier.height(10.dp))
        ToolCard(Icons.Default.PictureAsPdf, "Imágenes a PDF", "Convierte fotos de la galería en un PDF", onImages)
        Spacer(Modifier.height(10.dp))
        ToolCard(
            Icons.Default.Folder,
            "Mis documentos",
            if (documentCount == 0) "Aún no hay archivos guardados" else "$documentCount archivo(s) guardado(s)",
            onDocuments
        )

        Spacer(Modifier.height(26.dp))
        SectionLabel("CONSEJOS PARA ESCANEAR MEJOR")
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, Palette.PanelHigh, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Tip("Apoya el documento sobre una superficie que contraste (hoja clara sobre mesa oscura).")
            Tip("Evita sombras de tu mano o del móvil; la luz de frente funciona mejor.")
            Tip("Usa la captura automática: dispara sola cuando el documento está quieto.")
        }

        Spacer(Modifier.height(26.dp))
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
private fun SectionLabel(text: String) {
    Text(text, color = Palette.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
}

@Composable
private fun MiniTag(text: String) {
    Text(
        text,
        color = Palette.Ink,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(Palette.Ink.copy(alpha = 0.14f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    )
}

@Composable
private fun Tip(text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Palette.Orange, modifier = Modifier.size(18.dp))
        Text(text, color = Palette.Muted, fontSize = 13.sp, lineHeight = 18.sp)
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
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, color = Palette.Muted, fontSize = 12.sp)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Palette.Muted)
    }
}
