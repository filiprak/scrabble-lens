package com.scrabblelens.app.vision

import kotlin.math.abs

data class Point(val x: Double, val y: Double)

/** An RGB picture; [pixels] are 0xRRGGBB (any alpha is ignored). */
class RgbImage(val width: Int, val height: Int, val pixels: IntArray) {
    /** Shrinks by averaging so that the long side is at most [maxSide]; never enlarges. */
    fun shrink(maxSide: Int): RgbImage {
        val long = maxOf(width, height)
        if (long <= maxSide) return this
        val w = maxOf(1, width * maxSide / long)
        val h = maxOf(1, height * maxSide / long)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = (y.toLong() * height / h).toInt()
            val y1 = maxOf(y0 + 1, ((y + 1L) * height / h).toInt())
            for (x in 0 until w) {
                val x0 = (x.toLong() * width / w).toInt()
                val x1 = maxOf(x0 + 1, ((x + 1L) * width / w).toInt())
                var r = 0; var g = 0; var b = 0
                for (yy in y0 until y1) for (xx in x0 until x1) {
                    val p = pixels[yy * width + xx]
                    r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255
                }
                val n = (y1 - y0) * (x1 - x0)
                out[y * w + x] = (r / n shl 16) or (g / n shl 8) or (b / n)
            }
        }
        return RgbImage(w, h, out)
    }

    /** Bilinear color at ([x], [y]) into [out] (r, g, b in 0..255); false outside the picture. */
    fun sample(x: Double, y: Double, out: DoubleArray): Boolean {
        val fx = x - 0.5
        val fy = y - 0.5
        if (!(fx >= 0 && fy >= 0 && fx < width - 1 && fy < height - 1)) return false
        val x0 = fx.toInt()
        val y0 = fy.toInt()
        val ax = fx - x0
        val ay = fy - y0
        val i = y0 * width + x0
        val p00 = pixels[i]; val p10 = pixels[i + 1]
        val p01 = pixels[i + width]; val p11 = pixels[i + width + 1]
        for (c in 0..2) {
            val s = 16 - 8 * c
            val top = (p00 shr s and 255) * (1 - ax) + (p10 shr s and 255) * ax
            val bottom = (p01 shr s and 255) * (1 - ax) + (p11 shr s and 255) * ax
            out[c] = top * (1 - ay) + bottom * ay
        }
        return true
    }
}

/** A projective map; [m] is a row-major 3x3 matrix. */
class Homography(val m: DoubleArray) {
    fun map(x: Double, y: Double): Point {
        val w = m[6] * x + m[7] * y + m[8]
        return Point((m[0] * x + m[1] * y + m[2]) / w, (m[3] * x + m[4] * y + m[5]) / w)
    }

    /** First [other], then this. */
    operator fun times(other: Homography): Homography = Homography(DoubleArray(9) { i ->
        (0..2).sumOf { k -> m[i / 3 * 3 + k] * other.m[k * 3 + i % 3] }
    })

    fun scaled(factor: Double) = Homography(doubleArrayOf(factor, 0.0, 0.0, 0.0, factor, 0.0, 0.0, 0.0, 1.0)) * this

    companion object {
        /** The map taking each of the four [from] points to its [to] point; null if degenerate. */
        fun fromPoints(from: List<Point>, to: List<Point>): Homography? {
            val a = Array(8) { DoubleArray(9) }
            for (i in 0..3) {
                val (x, y) = from[i]
                val (u, v) = to[i]
                a[2 * i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
                a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
            }
            val h = solve(a) ?: return null
            return Homography(h + 1.0)
        }

        /** Gauss-Jordan elimination on an n x (n + 1) system; null if singular. */
        fun solve(a: Array<DoubleArray>): DoubleArray? {
            val n = a.size
            for (c in 0 until n) {
                val pivot = (c until n).maxBy { abs(a[it][c]) }
                if (abs(a[pivot][c]) < 1e-12) return null
                a[c] = a[pivot].also { a[pivot] = a[c] }
                for (r in 0 until n) if (r != c) {
                    val f = a[r][c] / a[c][c]
                    if (f != 0.0) for (k in c..n) a[r][k] -= f * a[c][k]
                }
            }
            return DoubleArray(n) { a[it][n] / a[it][it] }
        }
    }
}
