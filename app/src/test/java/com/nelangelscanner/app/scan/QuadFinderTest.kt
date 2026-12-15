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
}
