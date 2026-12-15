package com.nelangelscanner.app.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.InputStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Operaciones de imagen 100 % locales: detección, perspectiva, filtros, rotación y E/S. */
object ImageOps {

    /** Proporción de un DNI/tarjeta ID-1 (85,6 x 54 mm). */
    const val ID_CARD_ASPECT = 85.6f / 54f

    val FULL_CORNERS = listOf(Corner(0f, 0f), Corner(1f, 0f), Corner(1f, 1f), Corner(0f, 1f))
    val DEFAULT_CORNERS = listOf(Corner(0.07f, 0.07f), Corner(0.93f, 0.07f), Corner(0.93f, 0.93f), Corner(0.07f, 0.93f))

    private const val DETECT_SIZE = 320

    // ---------- Detección ----------

    /** Devuelve las esquinas detectadas (TL, TR, BR, BL) o null si no hay un documento claro. */
    fun detectCorners(bitmap: Bitmap): List<Corner>? {
        val longest = max(bitmap.width, bitmap.height)
        val scale = min(1f, DETECT_SIZE.toFloat() / longest)
        val w = max(16, (bitmap.width * scale).roundToInt())
        val h = max(16, (bitmap.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()
        val gray = IntArray(w * h) { luma(px[it]) }
        return QuadFinder.find(gray, w, h)
    }

    private fun luma(c: Int): Int =
        (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000

    // ---------- Perspectiva ----------

    /**
     * Endereza el cuadrilátero [corners] a un rectángulo. Si [aspect] (ancho/alto) no es nulo,
     * fuerza esa proporción (p. ej. la del DNI).
     */
    fun warp(src: Bitmap, corners: List<Corner>, maxDim: Int, aspect: Float? = null): Bitmap {
        val sw = src.width.toFloat()
        val sh = src.height.toFloat()
        val p = corners.map { PointF(it.x * sw, it.y * sh) }

        var outW = max(dist(p[0], p[1]), dist(p[3], p[2]))
        var outH = max(dist(p[0], p[3]), dist(p[1], p[2]))
        if (aspect != null) {
            val longest = max(outW, outH)
            if (outW >= outH) { outW = longest; outH = longest / aspect } else { outH = longest; outW = longest / aspect }
        }
        val scale = min(1f, maxDim / max(outW, outH))
        val w = max(1, (outW * scale).roundToInt())
        val h = max(1, (outH * scale).roundToInt())

        val srcPts = floatArrayOf(p[0].x, p[0].y, p[1].x, p[1].y, p[2].x, p[2].y, p[3].x, p[3].y)
        val dstPts = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
        val matrix = Matrix()
        matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    private fun dist(a: PointF, b: PointF): Float = hypot(a.x - b.x, a.y - b.y)

    // ---------- Filtros ----------

    fun applyFilter(src: Bitmap, filter: PageFilter): Bitmap = when (filter) {
        PageFilter.ORIGINAL -> src
        PageFilter.AUTO -> flatten(src, grayscale = false)
        PageFilter.GRAYSCALE -> flatten(src, grayscale = true)
        PageFilter.BLACK_WHITE -> adaptiveThreshold(src)
    }

    /** Corrige iluminación y sombras dividiendo por el fondo local estimado (efecto "escáner"). */
    private fun flatten(src: Bitmap, grayscale: Boolean): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val gray = IntArray(w * h) { luma(px[it]) }
        val integral = integral(gray, w, h)
        val r = max(8, max(w, h) / 10)

        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val mean = windowMean(integral, w, h, x, y, r)
                val background = (mean * 1.04f).coerceIn(110f, 255f)
                val gain = 255f / background
                val c = px[i]
                if (grayscale) {
                    val v = boost(gray[i] * gain)
                    px[i] = Color.rgb(v, v, v)
                } else {
                    px[i] = Color.rgb(boost(Color.red(c) * gain), boost(Color.green(c) * gain), boost(Color.blue(c) * gain))
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun boost(v: Float): Int = (((v - 128f) * 1.08f) + 128f).roundToInt().coerceIn(0, 255)

    /** Binarización adaptativa (texto negro sobre fondo blanco puro). */
    private fun adaptiveThreshold(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val gray = IntArray(w * h) { luma(px[it]) }
        val integral = integral(gray, w, h)
        val r = max(8, max(w, h) / 24)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val mean = windowMean(integral, w, h, x, y, r)
                px[i] = if (gray[i] < mean * 0.88f) Color.BLACK else Color.WHITE
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun integral(gray: IntArray, w: Int, h: Int): IntArray {
        val iw = w + 1
        val out = IntArray(iw * (h + 1))
        for (y in 0 until h) {
            var row = 0
            for (x in 0 until w) {
                row += gray[y * w + x]
                out[(y + 1) * iw + (x + 1)] = out[y * iw + (x + 1)] + row
            }
        }
        return out
    }

    private fun windowMean(integral: IntArray, w: Int, h: Int, x: Int, y: Int, r: Int): Int {
        val x0 = max(0, x - r)
        val x1 = min(w, x + r + 1)
        val y0 = max(0, y - r)
        val y1 = min(h, y + r + 1)
        val iw = w + 1
        val sum = integral[y1 * iw + x1] - integral[y0 * iw + x1] - integral[y1 * iw + x0] + integral[y0 * iw + x0]
        return sum / ((x1 - x0) * (y1 - y0))
    }

    // ---------- Pipeline ----------

    fun rotate(src: Bitmap, degrees: Int): Bitmap {
        val d = ((degrees % 360) + 360) % 360
        if (d == 0) return src
        val m = Matrix()
        m.postRotate(d.toFloat())
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    /** Recorte + filtro + rotación. No modifica [src]. */
    fun render(src: Bitmap, page: ScanPage, maxDim: Int, aspect: Float?): Bitmap {
        val warped = warp(src, page.corners, maxDim, aspect)
        val filtered = applyFilter(warped, page.filter)
        if (filtered !== warped) warped.recycle()
        val rotated = rotate(filtered, page.rotation)
        if (rotated !== filtered) filtered.recycle()
        return rotated
    }

    // ---------- Entrada / salida ----------

    fun limit(bmp: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bmp.width, bmp.height)
        if (longest <= maxDim) return bmp
        val s = maxDim.toFloat() / longest
        val out = Bitmap.createScaledBitmap(bmp, (bmp.width * s).roundToInt(), (bmp.height * s).roundToInt(), true)
        if (out !== bmp) bmp.recycle()
        return out
    }

    private fun decodeStream(open: () -> InputStream?, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = open()?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        return limit(bmp, maxDim)
    }

    fun decodeFile(file: File, maxDim: Int): Bitmap? =
        try { decodeStream({ file.inputStream() }, maxDim) } catch (e: Exception) { null }

    fun decodeUri(context: Context, uri: Uri, maxDim: Int): Bitmap? = try {
        val resolver = context.contentResolver
        val bmp = decodeStream({ resolver.openInputStream(uri) }, maxDim)
        if (bmp == null) null else {
            val rot = exifRotation { resolver.openInputStream(uri) }
            val rotated = rotate(bmp, rot)
            if (rotated !== bmp) bmp.recycle()
            rotated
        }
    } catch (e: Exception) {
        null
    }

    private fun exifRotation(open: () -> InputStream?): Int = try {
        open()?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    } catch (e: Exception) {
        0
    }

    fun saveJpeg(bmp: Bitmap, file: File, quality: Int = 92) {
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
    }
}
