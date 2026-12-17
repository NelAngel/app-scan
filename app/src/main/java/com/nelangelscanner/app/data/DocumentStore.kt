package com.nelangelscanner.app.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.roundToInt

data class StoredDoc(val file: File, val name: String, val sizeBytes: Long, val modified: Long)

/** Almacén privado de PDF en el almacenamiento interno de la app. */
class DocumentStore(private val context: Context) {

    private val dir: File
        get() = File(context.filesDir, "documents").also { it.mkdirs() }

    fun list(): List<StoredDoc> =
        dir.listFiles { f: File -> f.isFile && f.extension.equals("pdf", ignoreCase = true) }
            .orEmpty()
            .sortedByDescending { it.lastModified() }
            .map { StoredDoc(it, it.nameWithoutExtension, it.length(), it.lastModified()) }

    fun sanitize(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), "_").trim().take(80)
        return cleaned.ifBlank { "Documento" }
    }

    fun uniqueFile(rawName: String): File {
        val base = sanitize(rawName)
        var candidate = File(dir, "$base.pdf")
        var n = 2
        while (candidate.exists()) {
            candidate = File(dir, "$base ($n).pdf")
            n++
        }
        return candidate
    }

    fun rename(doc: StoredDoc, newName: String): Boolean {
        val target = File(dir, sanitize(newName) + ".pdf")
        if (target == doc.file) return true
        if (target.exists()) return false
        return doc.file.renameTo(target)
    }

    fun delete(doc: StoredDoc): Boolean = doc.file.delete()

    fun uriFor(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** Copia el PDF a Descargas/SERVICIOS DIGITALES LYGANE (Android 10+). */
    fun exportToDownloads(file: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SERVICIOS DIGITALES LYGANE")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            val stream = resolver.openOutputStream(uri) ?: error("sin flujo de salida")
            stream.use { out -> file.inputStream().use { it.copyTo(out) } }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }

    /** Miniatura de la primera página. */
    fun thumbnail(file: File, width: Int): Bitmap? = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            val renderer = PdfRenderer(pfd)
            try {
                if (renderer.pageCount == 0) null else {
                    val page = renderer.openPage(0)
                    try {
                        val h = (width * page.height.toFloat() / page.width).roundToInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    } finally {
                        page.close()
                    }
                }
            } finally {
                renderer.close()
            }
        }
    } catch (e: Exception) {
        null
    }
}
