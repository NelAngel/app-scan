package com.nelangelscanner.app.scan

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Detecta el cuadrilátero de un documento en una imagen en escala de grises,
 * 100 % local y sin librerías externas.
 *
 * Método principal (como los escáneres profesionales): bordes de Sobel -> transformada de
 * Hough con votos orientados -> líneas agrupadas por orientación (se conservan las más
 * fuertes y las más externas) -> se prueban combinaciones de dos pares de líneas casi
 * paralelas y casi perpendiculares -> gana el cuadrilátero con más borde real a lo largo
 * de sus cuatro lados. Funciona con poco contraste, sombras y texto dentro del documento.
 *
 * Respaldo: segmentación por umbral de Otsu + componentes conexas.
 */
object QuadFinder {

    private class Candidate(val corners: List<Corner>, val score: Float)
    private class Line(val votes: Int, val theta: Int, val rho: Int)
    private class LinePair(val a: Int, val b: Int, val mean: Double)
    private class Family(val theta: Int) {
        val lines = ArrayList<Line>()
        val norm = ArrayList<Int>()
    }

    private val COS = DoubleArray(200) { Math.cos(Math.toRadians((it - 10).toDouble())) }
    private val SIN = DoubleArray(200) { Math.sin(Math.toRadians((it - 10).toDouble())) }

    /** @return esquinas TL, TR, BR, BL normalizadas, o null si no hay documento claro. */
    fun find(gray: IntArray, w: Int, h: Int): List<Corner>? {
        if (w < 16 || h < 16 || gray.size < w * h) return null
        return findByLines(gray, w, h) ?: findByRegion(gray, w, h)
    }

    // ---------------------------------------------------------------- líneas (Hough)

    private fun findByLines(gray: IntArray, w: Int, h: Int): List<Corner>? {
        val ang = edgeAngles(gray, w, h)
        val lines = houghLines(ang, w, h)
        if (lines.size < 4) return null
        val m = min(w, h)

        val pairs = ArrayList<LinePair>()
        for (i in lines.indices) {
            for (j in i + 1 until lines.size) {
                if (angDiff(lines[i].theta, lines[j].theta) <= 30 && lineSep(lines[i], lines[j]) >= 0.2 * m) {
                    pairs.add(LinePair(i, j, meanAngle(lines[i].theta, lines[j].theta)))
                }
            }
        }

        var best: Candidate? = null
        val xs = FloatArray(4)
        val ys = FloatArray(4)
        val px = DoubleArray(4)
        val py = DoubleArray(4)
        for (a in pairs.indices) {
            for (b in a + 1 until pairs.size) {
                val p = pairs[a]
                val q = pairs[b]
                if (p.a == q.a || p.a == q.b || p.b == q.a || p.b == q.b) continue
                val dev = angDiffD(p.mean, q.mean)
                if (dev < 60.0 || dev > 120.0) continue

                val i0 = intersect(lines[p.a], lines[q.a]) ?: continue
                val i1 = intersect(lines[p.a], lines[q.b]) ?: continue
                val i2 = intersect(lines[p.b], lines[q.b]) ?: continue
                val i3 = intersect(lines[p.b], lines[q.a]) ?: continue
                px[0] = i0[0]; py[0] = i0[1]
                px[1] = i1[0]; py[1] = i1[1]
                px[2] = i2[0]; py[2] = i2[1]
                px[3] = i3[0]; py[3] = i3[1]

                var outside = false
                for (k in 0..3) {
                    if (px[k] < -0.08 * w || px[k] > 1.08 * w || py[k] < -0.08 * h || py[k] > 1.08 * h) outside = true
                }
                if (outside) continue

                orderPoints(px, py, xs, ys)
                if (!isConvex(xs, ys)) continue
                val fraction = polygonArea(xs, ys) / (w * h).toFloat()
                if (fraction < 0.12f || fraction > 1.05f) continue

                var sum = 0f
                var minSide = 1f
                for (k in 0..3) {
                    val n = (k + 1) % 4
                    val s = sideSupport(xs[k], ys[k], xs[n], ys[n], ang, w, h)
                    sum += s
                    if (s < minSide) minSide = s
                }
                val avg = sum / 4f
                if (avg < 0.45f || minSide < 0.2f) continue

                val score = (0.7f * avg + 0.3f * minSide) *
                    min(fraction, 1f).pow(1.2f) *
                    (1f - 0.4f * (abs(dev - 90.0) / 30.0).toFloat())
                val current = best
                if (current == null || score > current.score) {
                    val corners = List(4) {
                        Corner((xs[it] / (w - 1)).coerceIn(0f, 1f), (ys[it] / (h - 1)).coerceIn(0f, 1f))
                    }
                    best = Candidate(corners, score)
                }
            }
        }
        return best?.corners
    }

    /** Ángulo (0..179) de la normal del gradiente en cada píxel de borde; -1 si no es borde. */
    private fun edgeAngles(gray: IntArray, w: Int, h: Int): IntArray {
        val sm = boxBlur(gray, w, h)
        val mag = IntArray(w * h)
        val gxs = IntArray(w * h)
        val gys = IntArray(w * h)
        val hist = IntArray(2048)
        var n = 0
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val gx = (sm[i - w + 1] + 2 * sm[i + 1] + sm[i + w + 1]) - (sm[i - w - 1] + 2 * sm[i - 1] + sm[i + w - 1])
                val gy = (sm[i + w - 1] + 2 * sm[i + w] + sm[i + w + 1]) - (sm[i - w - 1] + 2 * sm[i - w] + sm[i - w + 1])
                val m = abs(gx) + abs(gy)
                gxs[i] = gx
                gys[i] = gy
                mag[i] = m
                hist[min(m, 2047)]++
                n++
            }
        }
        val target = (n * 0.92).toInt()
        var cum = 0
        var p92 = 0
        for (v in 0 until 2048) {
            cum += hist[v]
            if (cum > target) { p92 = v; break }
        }
        val threshold = p92.coerceIn(28, 60)

        val ang = IntArray(w * h) { -1 }
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                if (mag[i] >= threshold) {
                    var a = Math.toDegrees(atan2(gys[i].toDouble(), gxs[i].toDouble()))
                    if (a < 0.0) a += 180.0
                    ang[i] = a.roundToInt() % 180
                }
            }
        }
        return ang
    }

    private fun houghLines(ang: IntArray, w: Int, h: Int): List<Line> {
        val diag = ceil(hypot(w.toDouble(), h.toDouble())).toInt()
        val rows = 2 * diag + 1
        val acc = IntArray(180 * rows)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val phi = ang[y * w + x]
                if (phi < 0) continue
                for (d in -10..10) {
                    val a = phi + d
                    var rho = x * COS[a + 10] + y * SIN[a + 10]
                    var t = a
                    if (t < 0) { t += 180; rho = -rho } else if (t >= 180) { t -= 180; rho = -rho }
                    acc[t * rows + rho.roundToInt() + diag]++
                }
            }
        }

        val minVotes = max(12, (0.25f * min(w, h)).toInt())
        val cands = ArrayList<Line>()
        for (t in 0 until 180) {
            val base = t * rows
            for (r in 1 until rows - 1) {
                val c = acc[base + r]
                if (c * 2 < minVotes) continue
                val left = acc[base + r - 1]
                val right = acc[base + r + 1]
                val v = left + c + right
                if (v >= minVotes && c >= left && c >= right) cands.add(Line(v, t, r - diag))
            }
        }
        cands.sortByDescending { it.votes }

        // Supresión de líneas casi idénticas.
        val chosen = ArrayList<Line>()
        for (ln in cands) {
            var ok = true
            for (o in chosen) {
                var dt = abs(ln.theta - o.theta)
                var rr = o.rho
                if (dt > 90) { dt = 180 - dt; rr = -o.rho }
                if (dt <= 6 && abs(ln.rho - rr) <= 10) { ok = false; break }
            }
            if (ok) chosen.add(ln)
            if (chosen.size >= 60) break
        }

        // Familias por orientación: nos quedamos con las más fuertes y las más externas.
        val fams = ArrayList<Family>()
        for (ln in chosen) {
            var placed = false
            for (f in fams) {
                if (angDiff(ln.theta, f.theta) <= 6) {
                    f.lines.add(ln)
                    f.norm.add(if (abs(ln.theta - f.theta) <= 90) ln.rho else -ln.rho)
                    placed = true
                    break
                }
            }
            if (!placed) {
                val f = Family(ln.theta)
                f.lines.add(ln)
                f.norm.add(ln.rho)
                fams.add(f)
            }
        }
        fams.sortByDescending { f -> f.lines.maxOf { it.votes } }

        val out = ArrayList<Line>()
        for (f in fams.take(6)) {
            val keep = LinkedHashSet<Line>()
            f.lines.take(2).forEach { keep.add(it) }
            var lo = 0
            var hi = 0
            for (i in f.norm.indices) {
                if (f.norm[i] < f.norm[lo]) lo = i
                if (f.norm[i] > f.norm[hi]) hi = i
            }
            keep.add(f.lines[lo])
            keep.add(f.lines[hi])
            out.addAll(keep)
        }
        return out
    }

    private fun angDiff(a: Int, b: Int): Int {
        val d = abs(a - b) % 180
        return min(d, 180 - d)
    }

    private fun angDiffD(a: Double, b: Double): Double {
        val d = abs(a - b) % 180.0
        return min(d, 180.0 - d)
    }

    private fun meanAngle(a: Int, b: Int): Double =
        if (abs(a - b) > 90) ((a + b + 180) / 2.0) % 180.0 else (a + b) / 2.0

    private fun lineSep(l1: Line, l2: Line): Double {
        var r2 = l2.rho
        if (abs(l1.theta - l2.theta) > 90) r2 = -r2
        return abs(l1.rho - r2).toDouble()
    }

    private fun intersect(l1: Line, l2: Line): DoubleArray? {
        val c1 = COS[l1.theta + 10]
        val s1 = SIN[l1.theta + 10]
        val c2 = COS[l2.theta + 10]
        val s2 = SIN[l2.theta + 10]
        val det = c1 * s2 - s1 * c2
        if (abs(det) < 1e-6) return null
        val x = (l1.rho * s2 - s1 * l2.rho) / det
        val y = (c1 * l2.rho - l1.rho * c2) / det
        return doubleArrayOf(x, y)
    }

    /** Ordena los 4 puntos en sentido horario empezando por la esquina superior izquierda. */
    private fun orderPoints(px: DoubleArray, py: DoubleArray, xs: FloatArray, ys: FloatArray) {
        val cx = (px[0] + px[1] + px[2] + px[3]) / 4.0
        val cy = (py[0] + py[1] + py[2] + py[3]) / 4.0
        val idx = (0..3).sortedBy { atan2(py[it] - cy, px[it] - cx) }
        var start = 0
        var bestSum = Double.MAX_VALUE
        for (n in 0..3) {
            val s = px[idx[n]] + py[idx[n]]
            if (s < bestSum) { bestSum = s; start = n }
        }
        for (n in 0..3) {
            val k = idx[(start + n) % 4]
            xs[n] = px[k].toFloat()
            ys[n] = py[k].toFloat()
        }
    }

    /** Fracción del lado (x0,y0)-(x1,y1) respaldada por bordes con la orientación correcta. */
    private fun sideSupport(x0: Float, y0: Float, x1: Float, y1: Float, ang: IntArray, w: Int, h: Int): Float {
        val dx = (x1 - x0).toDouble()
        val dy = (y1 - y0).toDouble()
        val length = hypot(dx, dy)
        if (length < 1.0) return 0.5f
        var normal = Math.toDegrees(atan2(dx, -dy)) % 180.0
        if (normal < 0.0) normal += 180.0

        val steps = max(1, (length / 2.0).toInt())
        var hits = 0
        var total = 0
        for (k in 0..steps) {
            val t = k.toDouble() / steps
            val x = x0 + dx * t
            val y = y0 + dy * t
            if (x < 2 || y < 2 || x > w - 3 || y > h - 3) continue
            total++
            val ix = x.roundToInt()
            val iy = y.roundToInt()
            var found = false
            var yy = iy - 2
            while (yy <= iy + 2 && !found) {
                var xx = ix - 2
                while (xx <= ix + 2) {
                    val a = ang[yy * w + xx]
                    if (a >= 0) {
                        val d = abs(a - normal) % 180.0
                        if (min(d, 180.0 - d) <= 22.0) { found = true; break }
                    }
                    xx++
                }
                yy++
            }
            if (found) hits++
        }
        if (total < 8) return 0.5f
        return hits.toFloat() / total
    }

    // ---------------------------------------------------------------- regiones (respaldo)

    private fun findByRegion(gray: IntArray, w: Int, h: Int): List<Corner>? {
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
