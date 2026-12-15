package com.nelangelscanner.app.scan

/**
 * Detecta el cuadrilátero de un documento en una imagen en escala de grises,
 * 100 % local y sin librerías externas.
 *
 * Método: suavizado -> umbral de Otsu -> componentes conexas (probando fondo claro y
 * oscuro) -> se elige la región grande, compacta y que menos toca el borde -> esquinas
 * por puntos extremos. Si nada es convincente devuelve null (el usuario ajusta a mano).
 */
object QuadFinder {

    private class Candidate(val corners: List<Corner>, val score: Float)

    /** @return esquinas TL, TR, BR, BL normalizadas, o null si no hay documento claro. */
    fun find(gray: IntArray, w: Int, h: Int): List<Corner>? {
        if (w < 16 || h < 16 || gray.size < w * h) return null
        val smooth = boxBlur(boxBlur(gray, w, h), w, h)
        val threshold = otsu(smooth)
        var best: Candidate? = null
        for (bright in booleanArrayOf(true, false)) {
            val mask = BooleanArray(w * h) { if (bright) smooth[it] > threshold else smooth[it] <= threshold }
            val candidate = bestComponent(mask, w, h)
            val current = best
            if (candidate != null && (current == null || candidate.score > current.score)) best = candidate
        }
        return best?.corners
    }

    private fun bestComponent(mask: BooleanArray, w: Int, h: Int): Candidate? {
        val total = (w * h).toFloat()
        val borderLen = (2 * (w + h) - 4).toFloat()
        val visited = BooleanArray(w * h)
        val stack = IntArray(w * h)
        var best: Candidate? = null

        for (start in mask.indices) {
            if (!mask[start] || visited[start]) continue

            var sp = 0
            stack[sp++] = start
            visited[start] = true

            var count = 0
            var touch = 0
            var minSum = Int.MAX_VALUE
            var maxSum = Int.MIN_VALUE
            var minDiff = Int.MAX_VALUE
            var maxDiff = Int.MIN_VALUE
            var iTL = start
            var iTR = start
            var iBR = start
            var iBL = start

            while (sp > 0) {
                val p = stack[--sp]
                val x = p % w
                val y = p / w
                count++
                if (x == 0 || y == 0 || x == w - 1 || y == h - 1) touch++
                val s = x + y
                val d = x - y
                if (s < minSum) { minSum = s; iTL = p }
                if (s > maxSum) { maxSum = s; iBR = p }
                if (d > maxDiff) { maxDiff = d; iTR = p }
                if (d < minDiff) { minDiff = d; iBL = p }

                if (x > 0) { val n = p - 1; if (mask[n] && !visited[n]) { visited[n] = true; stack[sp++] = n } }
                if (x < w - 1) { val n = p + 1; if (mask[n] && !visited[n]) { visited[n] = true; stack[sp++] = n } }
                if (y > 0) { val n = p - w; if (mask[n] && !visited[n]) { visited[n] = true; stack[sp++] = n } }
                if (y < h - 1) { val n = p + w; if (mask[n] && !visited[n]) { visited[n] = true; stack[sp++] = n } }
            }

            if (count < total * 0.05f) continue

            val xs = floatArrayOf((iTL % w).toFloat(), (iTR % w).toFloat(), (iBR % w).toFloat(), (iBL % w).toFloat())
            val ys = floatArrayOf((iTL / w).toFloat(), (iTR / w).toFloat(), (iBR / w).toFloat(), (iBL / w).toFloat())

            val area = polygonArea(xs, ys)
            val fraction = area / total
            if (fraction < 0.12f || fraction > 0.97f) continue
            if (count / area < 0.45f) continue
            val touchRatio = touch / borderLen
            if (touchRatio > 0.5f) continue
            if (!isConvex(xs, ys)) continue

            val score = fraction * (1f - touchRatio)
            val current = best
            if (current == null || score > current.score) {
                val corners = List(4) { Corner(xs[it] / (w - 1), ys[it] / (h - 1)) }
                best = Candidate(corners, score)
            }
        }
        return best
    }

    internal fun polygonArea(xs: FloatArray, ys: FloatArray): Float {
        var sum = 0f
        for (i in xs.indices) {
            val j = (i + 1) % xs.size
            sum += xs[i] * ys[j] - xs[j] * ys[i]
        }
        return kotlin.math.abs(sum) / 2f
    }

    internal fun isConvex(xs: FloatArray, ys: FloatArray): Boolean {
        val n = xs.size
        var positive = 0
        var negative = 0
        for (i in 0 until n) {
            val a = i
            val b = (i + 1) % n
            val c = (i + 2) % n
            val cross = (xs[b] - xs[a]) * (ys[c] - ys[b]) - (ys[b] - ys[a]) * (xs[c] - xs[b])
            if (cross > 0f) positive++ else if (cross < 0f) negative++
        }
        return positive == 0 || negative == 0
    }

    private fun boxBlur(src: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = maxOf(y - 1, 0)
            val y1 = minOf(y + 1, h - 1)
            for (x in 0 until w) {
                val x0 = maxOf(x - 1, 0)
                val x1 = minOf(x + 1, w - 1)
                var sum = 0
                var n = 0
                for (yy in y0..y1) for (xx in x0..x1) { sum += src[yy * w + xx]; n++ }
                out[y * w + x] = sum / n
            }
        }
        return out
    }

    private fun otsu(gray: IntArray): Int {
        val hist = IntArray(256)
        for (v in gray) hist[v.coerceIn(0, 255)]++
        val total = gray.size
        var sumAll = 0L
        for (i in 0..255) sumAll += i.toLong() * hist[i]
        var wB = 0
        var sumB = 0L
        var maxVar = -1.0
        var threshold = 127
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t.toLong() * hist[t]
            val mB = sumB.toDouble() / wB
            val mF = (sumAll - sumB).toDouble() / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > maxVar) { maxVar = between; threshold = t }
        }
        return threshold
    }
}
