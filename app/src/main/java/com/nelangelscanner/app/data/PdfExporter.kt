package com.nelangelscanner.app.data

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import java.io.File
import kotlin.math.min

/** Generación de PDF local con la API nativa de Android (sin dependencias). */
object PdfExporter {
    private const val A4_SHORT = 595
    private const val A4_LONG = 842

    private fun newPaint() = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /**
     * Una página A4 por imagen (apaisada si la imagen es apaisada). [render] produce cada
     * bitmap bajo demanda; todos se liberan al terminar de escribir el archivo.
     */
    fun write(out: File, count: Int, render: (Int) -> Bitmap) {
        val doc = PdfDocument()
        val keep = ArrayList<Bitmap>()
        try {
            for (i in 0 until count) {
                val bmp = render(i)
                keep += bmp
                val landscape = bmp.width > bmp.height
                val pw = if (landscape) A4_LONG else A4_SHORT
                val ph = if (landscape) A4_SHORT else A4_LONG
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
                page.canvas.drawColor(Color.WHITE)
                page.canvas.drawBitmap(bmp, null, fit(bmp, pw.toFloat(), ph.toFloat(), 14f), newPaint())
                doc.finishPage(page)
            }
            out.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
            keep.forEach { it.recycle() }
        }
    }

    /** Anverso y reverso del DNI en una sola hoja A4, uno sobre otro y centrados. */
    fun writeIdCard(out: File, cards: List<Bitmap>) {
        val doc = PdfDocument()
        try {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(A4_SHORT, A4_LONG, 1).create())
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            val border = Paint().apply { style = Paint.Style.STROKE; color = Color.LTGRAY; strokeWidth = 0.7f }
            var top = 110f
            for (bmp in cards) {
                var w = 340f
                var h = w * bmp.height / bmp.width
                if (h > 300f) { w = w * 300f / h; h = 300f }
                val left = (A4_SHORT - w) / 2f
                val rect = RectF(left, top, left + w, top + h)
                canvas.drawBitmap(bmp, null, rect, newPaint())
                canvas.drawRect(rect, border)
                top += h + 48f
            }
            doc.finishPage(page)
            out.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
            cards.forEach { it.recycle() }
        }
    }

    private fun fit(bmp: Bitmap, pw: Float, ph: Float, margin: Float): RectF {
        val availW = pw - 2 * margin
        val availH = ph - 2 * margin
        val scale = min(availW / bmp.width, availH / bmp.height)
        val w = bmp.width * scale
        val h = bmp.height * scale
        val left = (pw - w) / 2f
        val top = (ph - h) / 2f
        return RectF(left, top, left + w, top + h)
    }
}
