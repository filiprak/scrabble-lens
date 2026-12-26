package com.scrabblelens.app.hand

import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OkSignTest {
    /** A hand with the fingers up, wrist at the origin; fingers as base-to-tip points. */
    private fun hand(thumb: List<Pair<Int, Int>>, index: List<Pair<Int, Int>>, stretched: Boolean): FloatArray {
        val others = listOf(0 to 95, -20 to 90, -40 to 80).flatMap { (x, base) ->
            if (stretched) listOf(x to base, x to base + 40, x to base + 65, x to base + 85)
            else listOf(x to base, x to base + 30, x to base + 10, x to base - 10)
        }
        val points = listOf(0 to 0) + thumb + index + others
        return FloatArray(63) { i ->
            when (i % 3) { 0 -> points[i / 3].first.toFloat(); 1 -> -points[i / 3].second.toFloat(); else -> 0f }
        }
    }

    private val ringThumb = listOf(25 to 20, 45 to 45, 60 to 70, 62 to 95)
    private val ringIndex = listOf(25 to 92, 45 to 125, 66 to 120, 65 to 98)
    private val ok = hand(ringThumb, ringIndex, stretched = true)

    @Test
    fun okSignIsRecognizedInAnyDirectionAndSize() {
        for (turn in 0 until 8) for (scale in listOf(0.3, 1.0, 2.5)) {
            val a = turn * Math.PI / 4
            val turned = FloatArray(63) { i ->
                val x = ok[i / 3 * 3] * scale
                val y = ok[i / 3 * 3 + 1] * scale
                when (i % 3) { 0 -> x * cos(a) - y * sin(a); 1 -> x * sin(a) + y * cos(a); else -> 0.0 }.toFloat()
            }
            assertTrue(OkSign.matches(turned))
        }
    }

    @Test
    fun otherHandsAreNot() {
        val openThumb = listOf(25 to 20, 50 to 40, 70 to 60, 85 to 75)
        val straightIndex = listOf(25 to 92, 28 to 130, 30 to 155, 32 to 175)
        val curledIndex = listOf(25 to 92, 27 to 122, 26 to 105, 25 to 88)
        assertFalse("open hand", OkSign.matches(hand(openThumb, straightIndex, stretched = true)))
        assertFalse("pinch with the other fingers curled", OkSign.matches(hand(ringThumb, ringIndex, stretched = false)))
        assertFalse("fist", OkSign.matches(hand(listOf(25 to 20, 40 to 45, 38 to 70, 28 to 85), curledIndex, stretched = false)))
        assertFalse("nothing", OkSign.matches(FloatArray(63)))
    }
}
