package com.nelangelscanner.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nelangelscanner.app.scan.ScanMode
import com.nelangelscanner.app.ui.CameraScreen
import com.nelangelscanner.app.ui.DocumentsScreen
import com.nelangelscanner.app.ui.EditScreen
import com.nelangelscanner.app.ui.HomeScreen
import com.nelangelscanner.app.ui.NelangelTheme
import com.nelangelscanner.app.ui.Palette
import com.nelangelscanner.app.ui.ReviewScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            NelangelTheme {
                ScannerApp()
            }
        }
    }
}

@Composable
private fun ScannerApp(vm: ScannerViewModel = viewModel()) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        val text = vm.message
        if (text != null) {
            snackbar.showSnackbar(text)
            vm.message = null
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        vm.importUris(uris)
    }

    BackHandler(enabled = vm.screen != Screen.HOME) { vm.back() }

    Surface(modifier = Modifier.fillMaxSize(), color = Palette.Ink) {
        Box(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
            Crossfade(targetState = vm.screen, label = "screen") { screen ->
                when (screen) {
                    Screen.HOME -> HomeScreen(
                        documentCount = vm.documents.size,
                        onScanDocument = { vm.startSession(ScanMode.DOCUMENT); vm.go(Screen.CAMERA) },
                        onScanId = { vm.startSession(ScanMode.ID_CARD); vm.go(Screen.CAMERA) },
                        onImages = { vm.startSession(ScanMode.IMAGES); picker.launch("image/*") },
                        onDocuments = { vm.refreshDocuments(); vm.go(Screen.DOCUMENTS) },
                        onPdfTools = { context.startActivity(Intent(context, PdfToolsActivity::class.java)) }
                    )
                    Screen.CAMERA -> CameraScreen(vm, onOpenGallery = { picker.launch("image/*") })
                    Screen.REVIEW -> ReviewScreen(
                        vm,
                        onAddMore = {
                            if (vm.mode == ScanMode.IMAGES) picker.launch("image/*") else vm.go(Screen.CAMERA)
                        }
                    )
                    Screen.EDIT -> EditScreen(vm)
                    Screen.DOCUMENTS -> DocumentsScreen(vm)
                }
            }

            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))

            if (vm.busy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable(enabled = true, onClick = {}),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Palette.Accent)
                }
            }
        }
    }

    if (vm.confirmDiscard) {
        AlertDialog(
            onDismissRequest = { vm.confirmDiscard = false },
            title = { Text("¿Descartar el escaneo?") },
            text = { Text("Las páginas que no hayas guardado como PDF se perderán.") },
            confirmButton = {
                TextButton(onClick = { vm.discardSession() }) {
                    Text("Descartar", color = Palette.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.confirmDiscard = false }) { Text("Seguir editando", color = Palette.Accent) }
            }
        )
    }
}
