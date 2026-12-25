package com.scrabblelens.app.vision

import com.scrabblelens.app.game.Letters
import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.exp
import kotlin.math.max

/**
 * A small neural network that reads one tile, trained by tools/train_letters.py (the layers here
 * must match it). Runs on the phone without any library.
 */
class LetterReader(weights: InputStream) {
    private val conv = ArrayList<Pair<FloatArray, FloatArray>>()
    private val dense = ArrayList<Pair<FloatArray, FloatArray>>()

    init {
        DataInputStream(weights.buffered()).use { input ->
            fun tensor(size: Int): FloatArray {
                val count = input.readInt()
                require(count == size) { "letters.bin: expected $size values, got $count" }
                val scale = input.readFloat()
                return FloatArray(count) { input.readShort() * scale }
            }
            for (i in 0 until CHANNELS.size - 1) {
                conv += tensor(CHANNELS[i] * CHANNELS[i + 1] * 9) to tensor(CHANNELS[i + 1])
            }
            for (i in 0 until UNITS.size - 1) dense += tensor(UNITS[i] * UNITS[i + 1]) to tensor(UNITS[i + 1])
        }
    }

    /** Probabilities of the [CLASSES] classes for a [SIZE] x [SIZE] gray crop (any brightness scale). */
    fun read(gray: FloatArray): FloatArray {
        var x = normalize(gray)
        var side = SIZE
        conv.forEachIndexed { i, (w, b) ->
            x = pool(convolve(x, side, CHANNELS[i], w, b), side, CHANNELS[i + 1])
            side /= 2
        }
        dense.forEachIndexed { i, (w, b) ->
            val n = UNITS[i]
            x = FloatArray(UNITS[i + 1]) { o ->
                var sum = b[o]
                for (k in 0 until n) sum += w[o * n + k] * x[k]
                if (i < dense.size - 1) max(0f, sum) else sum
            }
        }
        val top = x.max()
        val e = FloatArray(x.size) { exp(x[it] - top) }
        val total = e.sum()
        return FloatArray(e.size) { e[it] / total }
    }

    private fun convolve(x: FloatArray, side: Int, inputs: Int, w: FloatArray, b: FloatArray): FloatArray {
        val area = side * side
        val out = FloatArray(b.size * area)
        for (o in b.indices) {
            val base = o * area
            for (i in 0 until inputs) for (ky in -1..1) for (kx in -1..1) {
                val weight = w[(o * inputs + i) * 9 + (ky + 1) * 3 + kx + 1]
                val x0 = max(0, -kx)
                val x1 = minOf(side, side - kx)
                for (y in max(0, -ky) until minOf(side, side - ky)) {
                    val to = base + y * side
                    val from = i * area + (y + ky) * side + kx
                    for (xx in x0 until x1) out[to + xx] += weight * x[from + xx]
                }
            }
            for (k in base until base + area) out[k] = max(0f, out[k] + b[o])
        }
        return out
    }

    private fun pool(x: FloatArray, side: Int, channels: Int): FloatArray {
        val half = side / 2
        return FloatArray(channels * half * half) { i ->
            val at = i / (half * half) * side * side + i % (half * half) / half * 2 * side + i % half * 2
            max(max(x[at], x[at + 1]), max(x[at + side], x[at + side + 1]))
        }
    }

    private fun normalize(gray: FloatArray): FloatArray {
        val inner = FloatArray(24 * 24) { gray[(8 + it / 24) * SIZE + 8 + it % 24] }
        inner.sort()
        val white = inner[(0.8 * inner.size).toInt()]
        val dark = inner[(0.04 * inner.size).toInt()]
        val span = maxOf(white - dark, 0.3f * white, 1e-3f)
        return FloatArray(gray.size) { (1 + (gray[it] - white) / span).coerceIn(-0.5f, 1.5f) }
    }

    companion object {
        const val SIZE = 40
        /** Board squares covered by a crop. */
        const val SPAN = 1.25
        val BLANK = Letters.ALPHABET.length
        val TURNED = BLANK + 1
        val CLASSES = TURNED + 1
        private val CHANNELS = intArrayOf(1, 16, 32, 48)
        private val UNITS = intArrayOf(48 * 25, 96, CLASSES)
    }
}
