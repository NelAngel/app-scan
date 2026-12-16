package com.nelangelscanner.app.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuadFinderTest {

    private fun rect(w: Int, h: Int, x0: Int, y0: Int, x1: Int, y1: Int, bg: Int, fg: Int) =
        IntArray(w * h) { i -> if ((i % w) in x0..x1 && (i / w) in y0..y1) fg else bg }

    private fun assertCorner(expectedX: Float, expectedY: Float, c: Corner, w: Int, h: Int) {
        assertEquals(expectedX / (w - 1), c.x, 0.04f)
        assertEquals(expectedY / (h - 1), c.y, 0.04f)
    }

    @Test
    fun detectsBrightPageOnDarkTable() {
        val w = 160
        val h = 120
        val q = QuadFinder.find(rect(w, h, 30, 20, 130, 100, bg = 40, fg = 220), w, h)
        assertNotNull(q)
        assertCorner(30f, 20f, q!![0], w, h)
        assertCorner(130f, 20f, q[1], w, h)
        assertCorner(130f, 100f, q[2], w, h)
        assertCorner(30f, 100f, q[3], w, h)
    }

    @Test
    fun detectsDarkPageOnBrightWall() {
        val w = 160
        val h = 120
        val q = QuadFinder.find(rect(w, h, 30, 20, 130, 100, bg = 230, fg = 50), w, h)
        assertNotNull(q)
        assertCorner(30f, 20f, q!![0], w, h)
        assertCorner(130f, 100f, q[2], w, h)
    }

    @Test
    fun returnsNullForUniformImage() {
        assertNull(QuadFinder.find(IntArray(160 * 120) { 100 }, 160, 120))
    }

    @Test
    fun convexityCheck() {
        // Cuadrado: convexo.
        assertTrue(QuadFinder.isConvex(floatArrayOf(0f, 10f, 10f, 0f), floatArrayOf(0f, 0f, 10f, 10f)))
        // Punta de flecha: cóncavo.
        assertFalse(QuadFinder.isConvex(floatArrayOf(0f, 10f, 4f, 0f), floatArrayOf(0f, 0f, 4f, 10f)))
    }

    @Test
    fun polygonArea() {
        assertEquals(100f, QuadFinder.polygonArea(floatArrayOf(0f, 10f, 10f, 0f), floatArrayOf(0f, 0f, 10f, 10f)), 0.001f)
    }

    // ---- Casos difíciles para el detector por líneas ----

    private fun inside(q: List<Pair<Float, Float>>, x: Float, y: Float): Boolean {
        var pos = false
        var neg = false
        for (i in 0 until 4) {
            val (x1, y1) = q[i]
            val (x2, y2) = q[(i + 1) % 4]
            val c = (x2 - x1) * (y - y1) - (y2 - y1) * (x - x1)
            if (c > 0) pos = true else if (c < 0) neg = true
        }
        return !(pos && neg)
    }

    private fun synth(
        w: Int, h: Int, q: List<Pair<Float, Float>>,
        bg: (Int, Int) -> Int, fg: Int, text: Boolean
    ) = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val ins = inside(q, x.toFloat(), y.toFloat())
        var v = if (ins) fg else bg(x, y)
        if (ins && text && y % 9 < 2 && (x * 7 + y * 3) % 11 > 2) v -= 70
        (v + ((x * 7919 + y * 104729) % 9) - 4).coerceIn(0, 255)
    }

    private fun assertQuad(q: List<Pair<Float, Float>>, got: List<Corner>?, w: Int, h: Int, tol: Float) {
        assertNotNull(got)
        for (k in 0 until 4) {
            assertEquals(q[k].first / (w - 1), got!![k].x, tol)
            assertEquals(q[k].second / (h - 1), got[k].y, tol)
        }
    }

    @Test
    fun detectsLowContrastPage() {
        val w = 240
        val h = 180
        val q = listOf(40f to 25f, 200f to 25f, 200f to 155f, 40f to 155f)
        assertQuad(q, QuadFinder.find(synth(w, h, q, { _, _ -> 170 }, 205, false), w, h), w, h, 0.05f)
    }

    @Test
    fun detectsRotatedPerspectivePageWithText() {
        val w = 240
        val h = 180
        val q = listOf(55f to 20f, 205f to 38f, 190f to 160f, 35f to 140f)
        assertQuad(q, QuadFinder.find(synth(w, h, q, { _, _ -> 70 }, 215, true), w, h), w, h, 0.05f)
    }

    @Test
    fun detectsPageOnShadowGradient() {
        val w = 240
        val h = 180
        val q = listOf(40f to 25f, 200f to 30f, 195f to 155f, 38f to 150f)
        assertQuad(q, QuadFinder.find(synth(w, h, q, { x, _ -> 50 + x / 2 }, 210, true), w, h), w, h, 0.05f)
    }

    @Test
    fun smallIdCardInTheMiddle() {
        val w = 240
        val h = 180
        val q = listOf(70f to 60f, 170f to 62f, 169f to 120f, 71f to 118f)
        assertQuad(q, QuadFinder.find(synth(w, h, q, { _, _ -> 80 }, 200, true), w, h), w, h, 0.06f)
    }
}
