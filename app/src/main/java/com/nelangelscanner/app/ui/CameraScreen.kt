package com.nelangelscanner.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.nelangelscanner.app.Screen
import com.nelangelscanner.app.ScannerViewModel
import com.nelangelscanner.app.scan.Corner
import com.nelangelscanner.app.scan.ImageOps
import com.nelangelscanner.app.scan.ScanMode
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.suspendCancellableCoroutine

private val RATIO_4_3: ResolutionSelector = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .build()

private suspend fun Context.awaitCameraProvider(): ProcessCameraProvider =
    suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener(
            {
                try {
                    cont.resume(future.get())
                } catch (e: Exception) {
                    cont.resumeWithException(e)
                }
            },
            ContextCompat.getMainExecutor(this)
        )
    }

@Composable
fun CameraScreen(vm: ScannerViewModel, onOpenGallery: () -> Unit) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (hasPermission) {
        CameraContent(vm, onOpenGallery)
    } else {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("Necesitamos la cámara", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(
                "La cámara se usa solo para capturar tus documentos. Las fotos se procesan en el dispositivo y nunca salen de él.",
                color = Palette.Muted,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            AppButton("Conceder permiso", { permissionLauncher.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            AppButton("Importar desde la galería", onOpenGallery, Modifier.fillMaxWidth(), icon = Icons.Default.PhotoLibrary, filled = false)
            Spacer(Modifier.height(10.dp))
            AppButton("Volver", { vm.back() }, Modifier.fillMaxWidth(), filled = false)
        }
    }
}

@Composable
private fun CameraContent(vm: ScannerViewModel, onOpenGallery: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(RATIO_4_3)
            .build()
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }

    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    var auto by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf<List<Corner>?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var shutter by remember { mutableIntStateOf(0) }
    val autoState = rememberUpdatedState(auto)
    val capturingState = rememberUpdatedState(capturing)

    fun takePhoto() {
        if (capturing) return
        capturing = true
        imageCapture.takePicture(captureExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                try {
                    val bitmap = image.toBitmap()
                    val rotation = image.imageInfo.rotationDegrees
                    vm.addCapture(bitmap, rotation)
                } catch (e: Exception) {
                    vm.message = "No se pudo procesar la foto"
                } finally {
                    image.close()
                    capturing = false
                }
            }

            override fun onError(exception: ImageCaptureException) {
                capturing = false
                vm.message = "No se pudo capturar la foto"
            }
        })
    }

    LaunchedEffect(Unit) {
        val cameraProvider = try {
            context.awaitCameraProvider()
        } catch (e: Exception) {
            vm.message = "No se pudo iniciar la cámara"
            return@LaunchedEffect
        }
        provider = cameraProvider

        val preview = Preview.Builder().setResolutionSelector(RATIO_4_3).build()
        preview.surfaceProvider = previewView.surfaceProvider

        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(RATIO_4_3)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        var lastRun = 0L
        var stable = 0
        var previous: List<Corner>? = null
        var cooldownUntil = 0L
        analysis.setAnalyzer(analysisExecutor) { proxy ->
            try {
                val now = SystemClock.elapsedRealtime()
                if (now - lastRun >= 120) {
                    lastRun = now
                    val raw = proxy.toBitmap()
                    val upright = ImageOps.rotate(raw, proxy.imageInfo.rotationDegrees)
                    val found = ImageOps.detectCorners(upright)
                    if (upright !== raw) upright.recycle()
                    raw.recycle()
                    live = found

                    val prev = previous
                    if (found != null) {
                        stable = if (prev != null && maxDelta(prev, found) < 0.02f) stable + 1 else 0
                        previous = found
                        if (autoState.value && stable >= 8 && now > cooldownUntil && !capturingState.value) {
                            stable = 0
                            cooldownUntil = now + 2500
                            shutter += 1
                        }
                    } else {
                        stable = 0
                        previous = null
                    }
                }
            } catch (e: Exception) {
                // Un fotograma fallido no debe detener la vista previa.
            } finally {
                proxy.close()
            }
        }

        try {
            cameraProvider.unbindAll()
            camera = cameraProvider.bindToLifecycle(
                lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture, analysis
            )
        } catch (e: Exception) {
            // Algunos dispositivos no admiten tres casos de uso a la vez: sin detección en vivo.
            try {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture
                )
            } catch (e2: Exception) {
                vm.message = "No se pudo iniciar la cámara"
            }
        }
    }

    LaunchedEffect(camera, torch) {
        camera?.cameraControl?.enableTorch(torch)
    }
    LaunchedEffect(shutter) {
        if (shutter > 0) takePhoto()
    }
    DisposableEffect(Unit) {
        onDispose {
            provider?.unbindAll()
            analysisExecutor.shutdown()
            captureExecutor.shutdown()
        }
    }

    val isId = vm.mode == ScanMode.ID_CARD
    val hint = when {
        isId && vm.pages.isEmpty() -> "Fotografía el ANVERSO del DNI"
        isId -> "Ahora el REVERSO del DNI"
        live != null -> "Documento detectado"
        else -> "Encuadra el documento sobre una superficie contrastada"
    }

    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = Color.White)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { auto = !auto }) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = "Captura automática",
                    tint = if (auto) Palette.Orange else Color.White
                )
            }
            if (camera?.cameraInfo?.hasFlashUnit() == true) {
                IconButton(onClick = { torch = !torch }) {
                    Icon(
                        if (torch) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = "Linterna",
                        tint = if (torch) Palette.Orange else Color.White
                    )
                }
            }
        }

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.aspectRatio(3f / 4f)) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val corners = live
                    if (corners != null && corners.size == 4) {
                        val pts = corners.map { Offset(it.x * size.width, it.y * size.height) }
                        val path = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            for (i in 1..3) lineTo(pts[i].x, pts[i].y)
                            close()
                        }
                        drawPath(path, Palette.Orange.copy(alpha = 0.18f))
                        drawPath(path, Palette.Orange, style = Stroke(width = 3.dp.toPx()))
                    }
                }
            }
            Text(
                text = hint,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                IconButton(onClick = onOpenGallery) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = "Galería", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }

            Box(
                modifier = Modifier
                    .size(78.dp)
                    .border(4.dp, Color.White, CircleShape)
                    .padding(7.dp)
                    .clip(CircleShape)
                    .background(if (capturing) Palette.Muted else Palette.Orange)
                    .clickable(enabled = !capturing) { takePhoto() },
                contentAlignment = Alignment.Center
            ) {
                if (capturing) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            }

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (vm.pages.isNotEmpty()) {
                    Text(
                        text = "Listo (${vm.pages.size})",
                        color = Palette.Ink,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Palette.Orange)
                            .clickable { vm.go(Screen.REVIEW) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

private fun maxDelta(a: List<Corner>, b: List<Corner>): Float {
    var m = 0f
    for (i in a.indices) m = max(m, max(abs(a[i].x - b[i].x), abs(a[i].y - b[i].y)))
    return m
}
