package com.nelangelscanner.app.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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

    /**
     * Recuadro guía del DNI sobre la vista previa 3:4 (coordenadas normalizadas):
     * tarjeta apaisada centrada que ocupa el 88 % del ancho.
     */
    val ID_GUIDE = listOf(Corner(0.06f, 0.292f), Corner(0.94f, 0.292f), Corner(0.94f, 0.708f), Corner(0.06f, 0.708f))

    private const val DETECT_SIZE = 320

    // ---------- Detección ----------

    /** Devuelve las esquinas detectadas (TL, TR, BR, BL) o null si no hay un documento claro. */
    fun detectCorners(bitmap: Bitmap, detectSize: Int = DETECT_SIZE): List<Corner>? {
        val longest = max(bitmap.width, bitmap.height)
        val scale = min(1f, detectSize.toFloat() / longest)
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

    /** ¿El cuadrilátero detectado coincide con el recuadro guía (centro y tamaño parecidos)? */
    fun matchesGuide(detected: List<Corner>, guide: List<Corner>): Boolean {
        if (detected.size != 4 || guide.size != 4) return false
        val dc = centroid(detected)
        val gc = centroid(guide)
        val dist = hypot(dc.x - gc.x, dc.y - gc.y)
        val ratio = area(detected) / area(guide)
        return dist < 0.12f && ratio in 0.55f..1.7f
    }

    /** Usa lo detectado si encaja con la guía; si no, el propio recuadro guía. */
    fun snapToGuide(detected: List<Corner>?, guide: List<Corner>): List<Corner> =
        if (detected != null && matchesGuide(detected, guide)) detected else guide

    private fun centroid(c: List<Corner>) = Corner(c.sumOf { it.x.toDouble() }.toFloat() / c.size, c.sumOf { it.y.toDouble() }.toFloat() / c.size)

    private fun area(c: List<Corner>): Float =
        QuadFinder.polygonArea(FloatArray(4) { c[it].x }, FloatArray(4) { c[it].y })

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
        PageFilter.MAGIC -> step(step(flatten(src, grayscale = false)) { sharpen(it, 0.7f) }) { colorAdjust(it, 1.25f, 1.05f, 0f) }
        PageFilter.DOCUMENT -> step(flatten(src, grayscale = true)) { levels(it, 45, 228) }
        PageFilter.GRAYSCALE -> flatten(src, grayscale = true)
        PageFilter.PHOTOCOPY -> photocopy(src)
        PageFilter.BLACK_WHITE -> adaptiveThreshold(src)
        PageFilter.VIVID -> colorAdjust(src, 1.45f, 1.12f, 0f)
    }

    private inline fun step(prev: Bitmap, f: (Bitmap) -> Bitmap): Bitmap {
        val out = f(prev)
        if (out !== prev) prev.recycle()
        return out
    }

    /** Brillo y contraste manuales (-50..50). */
    fun adjust(src: Bitmap, brightness: Int, contrast: Int): Bitmap =
        colorAdjust(src, 1f, 1f + contrast / 100f, brightness * 1.7f)

    private fun colorAdjust(src: Bitmap, saturation: Float, contrast: Float, brightness: Float): Bitmap {
        val cm = ColorMatrix()
        cm.setSaturation(saturation)
        val t = (0.5f - 0.5f * contrast) * 255f + brightness
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, t,
                    0f, contrast, 0f, 0f, t,
                    0f, 0f, contrast, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(cm)
        Canvas(out).drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /** Ajuste de niveles: [black] pasa a 0 y [white] a 255. */
    private fun levels(src: Bitmap, black: Int, white: Int): Bitmap {
        val w = src.width
        val h = src.height
        val lut = IntArray(256) { ((it - black) * 255f / (white - black)).roundToInt().coerceIn(0, 255) }
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            px[i] = Color.rgb(lut[Color.red(c)], lut[Color.green(c)], lut[Color.blue(c)])
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** Nitidez 3x3: realza el contorno del texto. */
    private fun sharpen(src: Bitmap, amount: Float): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val yu = if (y > 0) y - 1 else y
            val yd = if (y < h - 1) y + 1 else y
            for (x in 0 until w) {
                val xl = if (x > 0) x - 1 else x
                val xr = if (x < w - 1) x + 1 else x
                val c = px[y * w + x]
                val l = px[y * w + xl]
                val r = px[y * w + xr]
                val u = px[yu * w + x]
                val d = px[yd * w + x]
                out[y * w + x] = Color.rgb(
                    sharpCh(Color.red(c), Color.red(l) + Color.red(r) + Color.red(u) + Color.red(d), amount),
                    sharpCh(Color.green(c), Color.green(l) + Color.green(r) + Color.green(u) + Color.green(d), amount),
                    sharpCh(Color.blue(c), Color.blue(l) + Color.blue(r) + Color.blue(u) + Color.blue(d), amount)
                )
            }
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        return bmp
    }

    private fun sharpCh(c: Int, sum4: Int, amount: Float): Int =
        (c + amount * (4 * c - sum4)).roundToInt().coerceIn(0, 255)

    /** Efecto fotocopia: umbral suave, conserva los tonos intermedios del texto. */
    private fun photocopy(src: Bitmap): Bitmap {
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
                val mean = max(1, windowMean(integral, w, h, x, y, r))
                val v = ((gray[i].toFloat() / mean - 0.72f) / (0.98f - 0.72f)).coerceIn(0f, 1f)
                val g = (v * v * (3f - 2f * v) * 255f).roundToInt()
                px[i] = Color.rgb(g, g, g)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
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

    /** Recorte + filtro + ajustes + rotación. No modifica [src]. */
    fun render(src: Bitmap, page: ScanPage, maxDim: Int, aspect: Float?): Bitmap {
        var current = warp(src, page.corners, maxDim, aspect)
        current = replace(current, applyFilter(current, page.filter))
        if (page.brightness != 0 || page.contrast != 0) {
            current = replace(current, adjust(current, page.brightness, page.contrast))
        }
        current = replace(current, rotate(current, page.rotation))
        return current
    }

    private fun replace(old: Bitmap, new: Bitmap): Bitmap {
        if (new !== old) old.recycle()
        return new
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
