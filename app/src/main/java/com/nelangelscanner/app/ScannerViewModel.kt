package com.nelangelscanner.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nelangelscanner.app.data.DocumentStore
import com.nelangelscanner.app.data.PdfExporter
import com.nelangelscanner.app.data.StoredDoc
import com.nelangelscanner.app.scan.Corner
import com.nelangelscanner.app.scan.ImageOps
import com.nelangelscanner.app.scan.PageFilter
import com.nelangelscanner.app.scan.ScanMode
import com.nelangelscanner.app.scan.ScanPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class Screen { HOME, CAMERA, REVIEW, EDIT, DOCUMENTS }

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    val store = DocumentStore(appContext)

    private val sessionDir: File
        get() = File(appContext.cacheDir, "session").also { it.mkdirs() }

    var screen by mutableStateOf(Screen.HOME)
        private set
    var mode by mutableStateOf(ScanMode.DOCUMENT)
        private set
    var editIndex by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var confirmDiscard by mutableStateOf(false)

    val pages = mutableStateListOf<ScanPage>()
    val documents = mutableStateListOf<StoredDoc>()

    init {
        // Limpia restos de sesiones anteriores (las fotos sin guardar no se conservan).
        sessionDir.listFiles()?.forEach { it.delete() }
        refreshDocuments()
    }

    // ---------- Navegación ----------

    fun go(target: Screen) { screen = target }

    fun startSession(newMode: ScanMode) {
        clearSession()
        mode = newMode
    }

    fun clearSession() {
        pages.forEach { it.file.delete() }
        pages.clear()
    }

    fun back() {
        when (screen) {
            Screen.HOME -> Unit
            Screen.CAMERA -> screen = if (pages.isEmpty()) Screen.HOME else Screen.REVIEW
            Screen.REVIEW -> if (pages.isEmpty()) screen = Screen.HOME else confirmDiscard = true
            Screen.EDIT -> screen = Screen.REVIEW
            Screen.DOCUMENTS -> screen = Screen.HOME
        }
    }

    fun discardSession() {
        clearSession()
        confirmDiscard = false
        screen = Screen.HOME
    }

    fun openEditor(index: Int) {
        editIndex = index
        screen = Screen.EDIT
    }

    fun aspectFor(m: ScanMode = mode): Float? = if (m == ScanMode.ID_CARD) ImageOps.ID_CARD_ASPECT else null

    // ---------- Captura e importación ----------

    private suspend fun createPage(bitmap: Bitmap, detect: Boolean, guide: List<Corner>? = null): ScanPage {
        val limited = ImageOps.limit(bitmap, SOURCE_MAX_DIM)
        val id = UUID.randomUUID().toString()
        val file = File(sessionDir, "$id.jpg")
        ImageOps.saveJpeg(limited, file, 92)
        val corners = when {
            mode == ScanMode.IMAGES -> ImageOps.FULL_CORNERS
            guide != null -> guide
            detect -> ImageOps.detectCorners(limited) ?: ImageOps.DEFAULT_CORNERS
            else -> ImageOps.DEFAULT_CORNERS
        }
        limited.recycle()
        val filter = if (mode == ScanMode.IMAGES) PageFilter.ORIGINAL else PageFilter.AUTO
        return ScanPage(id = id, file = file, corners = corners, filter = filter)
    }

    /** Llamado desde CameraX: [bitmap] llega sin rotar; [rotationDegrees] lo endereza. */
    fun addCapture(bitmap: Bitmap, rotationDegrees: Int, guide: List<Corner>? = null) {
        viewModelScope.launch(Dispatchers.Default) {
            val upright = ImageOps.rotate(bitmap, rotationDegrees)
            if (upright !== bitmap) bitmap.recycle()
            val page = createPage(upright, detect = true, guide = guide)
            withContext(Dispatchers.Main) {
                if (mode == ScanMode.ID_CARD && pages.size >= 2) {
                    page.file.delete()
                } else {
                    pages.add(page)
                    if (mode == ScanMode.ID_CARD && pages.size >= 2) screen = Screen.REVIEW
                }
            }
        }
    }

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            busy = true
            val created = withContext(Dispatchers.Default) {
                val list = mutableListOf<ScanPage>()
                for (uri in uris) {
                    val bmp = ImageOps.decodeUri(appContext, uri, SOURCE_MAX_DIM) ?: continue
                    list += createPage(bmp, detect = mode != ScanMode.IMAGES)
                }
                list
            }
            val room = if (mode == ScanMode.ID_CARD) (2 - pages.size).coerceAtLeast(0) else Int.MAX_VALUE
            created.take(room).forEach { pages.add(it) }
            created.drop(room).forEach { it.file.delete() }
            busy = false
            if (created.isEmpty()) message = "No se pudieron abrir las imágenes" else screen = Screen.REVIEW
        }
    }

    // ---------- Edición ----------

    fun updatePage(index: Int, transform: (ScanPage) -> ScanPage) {
        if (index in pages.indices) pages[index] = transform(pages[index])
    }

    fun deletePage(index: Int) {
        if (index !in pages.indices) return
        pages[index].file.delete()
        pages.removeAt(index)
    }

    fun movePage(index: Int, delta: Int) {
        val target = index + delta
        if (index !in pages.indices || target !in pages.indices) return
        val page = pages.removeAt(index)
        pages.add(target, page)
    }

    fun redetect(index: Int) {
        val page = pages.getOrNull(index) ?: return
        // En modo DNI el recorte siempre respeta el recuadro guía, sin buscar bordes.
        if (mode == ScanMode.ID_CARD) {
            updatePage(index) { it.copy(corners = ImageOps.ID_GUIDE) }
            return
        }
        viewModelScope.launch {
            val corners: List<Corner>? = withContext(Dispatchers.Default) {
                ImageOps.decodeFile(page.file, 700)?.let { bmp ->
                    val found = ImageOps.detectCorners(bmp)
                    bmp.recycle()
                    found
                }
            }
            val i = pages.indexOfFirst { it.id == page.id }
            if (corners == null) {
                message = "No se detectaron bordes. Ajusta las esquinas a mano."
            } else if (i >= 0) {
                updatePage(i) { it.copy(corners = corners) }
            }
        }
    }

    // ---------- PDF ----------

    fun savePdf(rawName: String) {
        if (pages.isEmpty() || busy) return
        val snapshot = pages.toList()
        val currentMode = mode
        viewModelScope.launch {
            busy = true
            val result = runCatching {
                withContext(Dispatchers.Default) {
                    val file = store.uniqueFile(rawName)
                    try {
                        val aspect = aspectFor(currentMode)
                        val renderPage: (Int) -> Bitmap = { i ->
                            val p = snapshot[i]
                            val src = ImageOps.decodeFile(p.file, SOURCE_MAX_DIM) ?: error("No se pudo leer la página")
                            try {
                                ImageOps.render(src, p, EXPORT_MAX_DIM, aspect)
                            } finally {
                                src.recycle()
                            }
                        }
                        if (currentMode == ScanMode.ID_CARD) {
                            PdfExporter.writeIdCard(file, snapshot.indices.map(renderPage))
                        } else {
                            PdfExporter.write(file, snapshot.size, renderPage)
                        }
                    } catch (e: Throwable) {
                        file.delete()
                        throw e
                    }
                    file
                }
            }
            busy = false
            val file = result.getOrNull()
            if (file != null) {
                clearSession()
                refreshDocuments()
                screen = Screen.DOCUMENTS
                message = "PDF guardado: ${file.nameWithoutExtension}"
            } else {
                message = "No se pudo crear el PDF. Prueba con menos páginas."
            }
        }
    }

    // ---------- Documentos ----------

    fun refreshDocuments() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { store.list() }
            documents.clear()
            documents.addAll(list)
        }
    }

    fun deleteDocument(doc: StoredDoc) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.delete(doc) }
            documents.remove(doc)
            message = "Documento eliminado"
        }
    }

    fun renameDocument(doc: StoredDoc, newName: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { store.rename(doc, newName) }
            if (ok) refreshDocuments() else message = "Ya existe un documento con ese nombre"
        }
    }

    fun exportDocument(doc: StoredDoc) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { store.exportToDownloads(doc.file) }
            message = if (ok) "Guardado en Descargas/SERVICIOS DIGITALES LYGANE" else "No se pudo guardar en Descargas"
        }
    }

    private companion object {
        const val SOURCE_MAX_DIM = 2600
        const val EXPORT_MAX_DIM = 1700
    }
}
