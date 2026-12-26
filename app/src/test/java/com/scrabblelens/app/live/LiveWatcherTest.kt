package com.scrabblelens.app.live

import com.scrabblelens.app.hand.HandView
import com.scrabblelens.app.vision.RgbImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveWatcherTest {
    private val ok = HandView(present = true, okSign = true)
    private val hand = HandView(present = true, okSign = false)
    private val none = HandView(present = false, okSign = false)

    private fun picture(brightness: Int, objectAt: Int? = null) = RgbImage(64, 48, IntArray(64 * 48) { i ->
        val v = if (objectAt != null && i % 64 in objectAt until objectAt + 16) 250 else brightness
        v shl 16 or (v shl 8) or v
    })

    private val board = picture(100)
    private val watcher = LiveWatcher()
    private var time = 0L

    /** Shows [view] for [frames] frames, 200 ms apart; true if a photo was asked for. */
    private fun show(view: HandView, frames: Int, image: RgbImage = board, paused: Boolean = false): Boolean =
        (1..frames).map { time += 200; watcher.onFrame(image, view, time, paused) }.any { it }

    @Test
    fun photoIsTakenOnceTheHandIsGone() {
        assertFalse(show(none, 10))
        assertFalse(show(ok, 5))
        assertEquals(LivePhase.HandAway, watcher.phase)
        assertFalse(show(hand, 20)) // still over the board
        assertFalse(show(none, 3))
        assertTrue(show(none, 3))
        assertFalse(show(none, 30)) // only once
    }

    @Test
    fun aGlimpseIsNotASign() {
        repeat(5) {
            assertFalse(show(ok, 1))
            assertFalse(show(hand, 5))
        }
        assertFalse(show(none, 20))
        assertEquals(LivePhase.Watching, watcher.phase)
    }

    @Test
    fun movementPostponesThePhotoButExposureDoesNot() {
        show(ok, 4)
        for (x in 0..40 step 8) assertFalse(show(none, 1, picture(100, objectAt = x)))
        assertFalse(show(none, 2))
        assertTrue((0..6).any { show(none, 1, picture(100 + it * 5)) })
    }

    @Test
    fun signsWhileReadingAreIgnored() {
        assertFalse(show(ok, 10, paused = true))
        assertEquals(LivePhase.Paused, watcher.phase)
        assertFalse(show(none, 10))
        show(ok, 3)
        assertTrue(show(none, 8))
    }
}
