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
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PhotoLibrary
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
    onDocuments: () -> Unit,
    onPdfTools: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        // Cabecera con logotipo
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(Brush.linearGradient(listOf(Palette.AccentSoft, Palette.AccentDeep)), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = Palette.Ink, modifier = Modifier.size(26.dp))
            }
            Column {
                Text("SD LYGANE SCAM", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("Escáner y herramientas PDF sin conexión", color = Palette.Muted, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(22.dp))

        // Tarjeta principal
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Palette.AccentSoft, Palette.Accent, Palette.AccentDeep)))
                .clickable(onClick = onScanDocument)
                .padding(24.dp)
        ) {
            Text("NUEVO ESCANEO", color = Palette.Ink.copy(alpha = 0.7f), fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "Convierte cualquier\ndocumento en PDF",
                color = Palette.Ink,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 30.sp
            )
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniTag("Sin internet")
                    MiniTag("Autodetección")
                }
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(Palette.Ink, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.DocumentScanner, contentDescription = "Escanear", tint = Palette.Accent, modifier = Modifier.size(28.dp))
                }
            }
        }

        Spacer(Modifier.height(26.dp))
        SectionLabel("HERRAMIENTAS")
        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolTile(Icons.Default.Description, "Documento", "Hojas y facturas", onScanDocument, Modifier.weight(1f))
            ToolTile(Icons.Default.Badge, "DNI", "Con recuadro guía", onScanId, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolTile(Icons.Default.PhotoLibrary, "Imágenes a PDF", "Desde la galería", onImages, Modifier.weight(1f))
            ToolTile(
                Icons.Default.Folder,
                "Mis archivos",
                if (documentCount == 0) "Sin documentos" else "$documentCount guardado(s)",
                onDocuments,
                Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(12.dp))
        ToolTile(
            Icons.Default.PictureAsPdf,
            "Herramientas PDF",
            "Unir, dividir, comprimir y convertir",
            onPdfTools,
            Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(26.dp))
        SectionLabel("CONSEJOS")
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, Palette.PanelHigh, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Tip("Apoya el documento sobre una superficie que contraste con él.")
            Tip("Evita sombras de tu mano; la luz de frente funciona mejor.")
            Tip("Activa la captura automática: dispara sola cuando todo está quieto.")
        }

        Spacer(Modifier.height(24.dp))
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
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
private fun Tip(text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(18.dp))
        Text(text, color = Palette.Muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun ToolTile(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Palette.Panel)
            .border(1.dp, Palette.PanelHigh, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(Palette.Accent.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Palette.Accent)
        }
        Spacer(Modifier.height(14.dp))
        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Spacer(Modifier.height(3.dp))
        Text(subtitle, color = Palette.Muted, fontSize = 12.sp)
    }
}
