package com.scrabblelens.app.hand

import com.scrabblelens.app.vision.RgbImage
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/** A neural network: takes one input tensor and returns its output tensors. */
fun interface Model {
    fun run(input: FloatArray): List<FloatArray>
}

/** What a picture shows. [okSign] is only true together with [present]. */
data class HandView(val present: Boolean, val okSign: Boolean)

/** A square part of the picture, possibly turned; all in pixels, [angle] in radians. */
data class Region(val x: Double, val y: Double, val size: Double, val angle: Double)

/**
 * Finds a hand and its joints with the two networks of Google's MediaPipe hand landmarker
 * (Apache 2.0). The networks are run directly instead of through the MediaPipe library, because
 * that library reports usage to Google. The steps around them follow MediaPipe's own.
 */
class HandDetector(private val palms: Model, private val joints: Model) {
    fun look(image: RgbImage): HandView {
        val region = handRegion(image) ?: return HandView(present = false, okSign = false)
        val hand = joints(image, region) ?: return HandView(present = true, okSign = false)
        return HandView(present = true, okSign = OkSign.matches(hand))
    }

    /** Where the hand is, turned so that its fingers point up; null if there is none. */
    fun handRegion(image: RgbImage): Region? {
        val side = max(image.width, image.height).toDouble()
        // The whole picture, centered in a square
        val whole = Region(image.width / 2.0, image.height / 2.0, side, 0.0)
        val (boxes, scores) = palms.run(crop(image, whole, PALM_INPUT))
        val best = scores.indices.maxBy { scores[it] }
        if (sigmoid(scores[best]) < MIN_PALM) return null

        fun value(k: Int) = boxes[best * VALUES + k].toDouble() / PALM_INPUT
        fun pictureX(v: Double) = (v - 0.5) * side + whole.x
        fun pictureY(v: Double) = (v - 0.5) * side + whole.y
        val anchor = ANCHORS[best]
        val x = pictureX(anchor.first + value(0))
        val y = pictureY(anchor.second + value(1))
        val size = max(value(2), value(3)) * side
        // From the wrist to the base of the middle finger
        val dx = value(4 + 2 * 2) - value(4)
        val dy = value(5 + 2 * 2) - value(5)
        val angle = atan2(dx, -dy)
        // The palm box is moved towards the fingers and enlarged to cover the hand
        val shift = 0.5 * value(3) * side
        return Region(x + sin(angle) * shift, y - cos(angle) * shift, size * 2.6, angle)
    }

    /** The 21 joints as x, y, z in the turned [region]; null if it holds no hand after all. */
    fun joints(image: RgbImage, region: Region): FloatArray? {
        val output = joints.run(crop(image, region, JOINT_INPUT))
        return output[0].takeIf { output[1][0] >= MIN_HAND }
    }

    companion object {
        const val PALM_INPUT = 192
        const val JOINT_INPUT = 224
        private const val VALUES = 18
        private const val MIN_PALM = 0.5
        private const val MIN_HAND = 0.5

        private fun sigmoid(x: Float) = 1 / (1 + exp(-x.toDouble().coerceIn(-100.0, 100.0)))

        /** Centers of the palm network's 2016 boxes: 2 per cell of 24x24, then 6 per cell of 12x12. */
        private val ANCHORS: List<Pair<Double, Double>> = buildList {
            for ((cells, boxes) in listOf(24 to 2, 12 to 6)) {
                for (y in 0 until cells) for (x in 0 until cells) {
                    repeat(boxes) { add((x + 0.5) / cells to (y + 0.5) / cells) }
                }
            }
        }

        /** The [region] as a [size] x [size] RGB picture with values 0..1; black outside [image]. */
        fun crop(image: RgbImage, region: Region, size: Int): FloatArray {
            val out = FloatArray(size * size * 3)
            val step = region.size / size
            val n = step.toInt().coerceIn(1, 3) // samples per pixel and direction when shrinking
            val c = cos(region.angle)
            val s = sin(region.angle)
            val rgb = DoubleArray(3)
            for (row in 0 until size) for (col in 0 until size) {
                val at = (row * size + col) * 3
                for (sy in 0 until n) for (sx in 0 until n) {
                    val u = (col + (sx + 0.5) / n - size / 2.0) * step
                    val v = (row + (sy + 0.5) / n - size / 2.0) * step
                    if (image.sample(region.x + u * c - v * s, region.y + u * s + v * c, rgb)) {
                        for (k in 0..2) out[at + k] += (rgb[k] / (255 * n * n)).toFloat()
                    }
                }
            }
            return out
        }
    }
}
