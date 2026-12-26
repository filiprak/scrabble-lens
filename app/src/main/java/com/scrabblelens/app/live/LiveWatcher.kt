package com.scrabblelens.app.live

import com.scrabblelens.app.hand.HandView
import com.scrabblelens.app.vision.RgbImage
import kotlin.math.abs

enum class LivePhase {
    /** Waiting for the OK sign. */
    Watching,
    /** The sign was given; waiting until the hand is gone and nothing moves. */
    HandAway,
    /** A photo is being taken or read, or a move waits for the user. */
    Paused,
}

/**
 * Decides when to take the photo of the board: after the OK sign, held for a moment, once the hand
 * has left the picture and the board is still.
 */
class LiveWatcher {
    var phase = LivePhase.Watching
        private set

    private var signs = 0
    private var lastSign = 0L
    private var clearSince = -1L
    private var previous: IntArray? = null

    /** [paused]: the last photo isn't settled yet. True: take the photo now. Times in ms. */
    fun onFrame(image: RgbImage, hand: HandView, time: Long, paused: Boolean): Boolean {
        val small = shrink(image)
        val still = previous?.let { isStill(it, small) } ?: false
        previous = small
        if (paused) {
            reset(LivePhase.Paused)
            return false
        }
        if (phase == LivePhase.Paused) phase = LivePhase.Watching

        if (phase == LivePhase.Watching) {
            if (hand.okSign) {
                signs = if (time - lastSign > SIGN_GAP) 1 else signs + 1
                lastSign = time
                if (signs >= SIGNS) reset(LivePhase.HandAway)
            }
            return false
        }
        if (hand.present || !still) {
            clearSince = -1
            return false
        }
        if (clearSince < 0) clearSince = time
        if (time - clearSince < CLEAR_FOR) return false
        reset(LivePhase.Paused)
        return true
    }

    private fun reset(to: LivePhase) {
        phase = to
        signs = 0
        clearSince = -1
    }

    internal companion object {
        /** The sign must be seen this often, without a longer gap between two sightings. */
        const val SIGNS = 3
        const val SIGN_GAP = 700L
        const val CLEAR_FOR = 800L

        private const val COLS = 32
        private const val ROWS = 24

        /** Mean brightness of a coarse grid, enough to notice a hand or a moving phone. */
        private fun shrink(image: RgbImage): IntArray {
            val sums = IntArray(COLS * ROWS)
            val counts = IntArray(COLS * ROWS)
            for (y in 0 until image.height step 3) for (x in 0 until image.width step 3) {
                val p = image.pixels[y * image.width + x]
                val cell = y * ROWS / image.height * COLS + x * COLS / image.width
                sums[cell] += (p shr 16 and 255) + (p shr 8 and 255) + (p and 255)
                counts[cell]++
            }
            return IntArray(sums.size) { sums[it] / (3 * maxOf(1, counts[it])) }
        }

        /** Ignores a change of brightness everywhere: the camera adjusts its exposure. */
        private fun isStill(a: IntArray, b: IntArray): Boolean {
            val shift = (b.sum() - a.sum()) / a.size
            return a.indices.count { abs(b[it] - a[it] - shift) > 10 } <= a.size / 50
        }
    }
}
