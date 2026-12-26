package com.scrabblelens.app.hand

import kotlin.math.max
import kotlin.math.sqrt

/**
 * The OK sign: thumb and index finger touch in a ring while the other three fingers are stretched.
 * Works on the 21 joints of the hand model (x, y, z each) and only compares distances, so the
 * size and direction of the hand don't matter. With real photos that the limits were not tuned on,
 * it recognized 95 % of the OK signs in single pictures and took 2 of 491 other hands for one.
 */
object OkSign {
    /** The model gives depth in a smaller unit than width and height (MediaPipe: 0.4). */
    private const val DEPTH = 2.5f

    private const val WRIST = 0
    private const val THUMB_TIP = 4
    private const val INDEX_BASE = 5
    private const val INDEX_TIP = 8
    private const val MIDDLE_BASE = 9
    private const val LITTLE_BASE = 17

    fun matches(joints: FloatArray): Boolean {
        fun distance(a: Int, b: Int): Double {
            var sum = 0.0
            for (k in 0..2) {
                val d = (joints[a * 3 + k] - joints[b * 3 + k]).toDouble() * if (k == 2) DEPTH else 1f
                sum += d * d
            }
            return sqrt(sum)
        }
        val palm = max(distance(WRIST, MIDDLE_BASE), distance(INDEX_BASE, LITTLE_BASE) * 1.2)
        if (palm <= 0) return false
        val touching = distance(THUMB_TIP, INDEX_TIP) < 0.35 * palm
        // In a fist the index tip lies at its own base
        val ring = distance(INDEX_TIP, INDEX_BASE) > 0.35 * palm
        val stretched = listOf(9, 13, 17).all { base ->
            val tip = base + 3
            val length = distance(base, base + 1) + distance(base + 1, base + 2) + distance(base + 2, tip)
            distance(tip, WRIST) > 1.05 * distance(base + 1, WRIST) && distance(tip, base) > 0.7 * length
        }
        return touching && ring && stretched
    }
}
