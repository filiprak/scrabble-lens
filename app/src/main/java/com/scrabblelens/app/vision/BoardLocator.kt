package com.scrabblelens.app.vision

import com.scrabblelens.app.game.Board
import com.scrabblelens.app.game.Premium
import kotlin.math.abs

/**
 * Where the 15x15 grid is in a photo. [grid] maps grid coordinates (x = column, y = row, 0..15)
 * to picture pixels. The premium squares look the same after a quarter turn, so the board may
 * still be turned; [BoardReader] settles that from the letters.
 */
class BoardLocation(val grid: Homography, val confidence: Double) {
    val corners: List<Point>
        get() = listOf(grid.map(0.0, 0.0), grid.map(15.0, 0.0), grid.map(15.0, 15.0), grid.map(0.0, 15.0))
}

/**
 * Finds the board in three steps: the outline of its teal area gives a first guess, the pattern
 * of premium squares fixes which square is which, and the white grid lines give the exact fit.
 */
object BoardLocator {
    private const val WORK_SIDE = 1000
    private const val N = Board.SIZE

    /** Full boards with 98 tiles get about 0.6. Below this the grid is a guess, and the user should place the corners. */
    const val MIN_CONFIDENCE = 0.48

    // The teal area around the grid, in squares
    private const val LEFT = -1.04
    private const val RIGHT = 16.0
    private const val TOP = -0.65
    private const val BOTTOM = 16.5

    private const val OTHER: Byte = 0
    private const val TEAL: Byte = 1
    private const val NAVY: Byte = 2
    private const val RED: Byte = 3
    private const val YELLOW: Byte = 4
    private const val GREEN: Byte = 5

    fun locate(image: RgbImage): BoardLocation? {
        val work = image.shrink(WORK_SIDE)
        return LIGHTS.mapNotNull { locate(image, work, classify(work, it)) }.maxByOrNull { it.confidence }
    }

    private fun locate(image: RgbImage, work: RgbImage, classes: ByteArray): BoardLocation? {
        val quad = outline(classes, work.width, work.height) ?: return null
        val area = listOf(Point(LEFT, TOP), Point(RIGHT, TOP), Point(RIGHT, BOTTOM), Point(LEFT, BOTTOM))
        val best = (0..3).mapNotNull { turn ->
            Homography.fromPoints(area, List(4) { quad[(it + turn) % 4] })
                ?.let { matchColors(classes, work.width, work.height, it) }
        }.maxByOrNull { it.second } ?: return null
        return finish(work, classes, best.first, image)
    }

    /** Fits the grid lines starting from [corners] placed by the user (in [image] pixels). */
    fun refine(image: RgbImage, corners: List<Point>): BoardLocation? {
        val work = image.shrink(WORK_SIDE)
        val scale = work.width.toDouble() / image.width
        val start = Homography.fromPoints(GRID_CORNERS, corners.map { Point(it.x * scale, it.y * scale) })
            ?: return null
        val exact = BoardLocation(start.scaled(1 / scale), 1.0)
        // Keep the user's corners when the lines would pull them far away
        val fitted = LIGHTS.map { finish(work, classify(work, it), start, image) }.maxBy { it.confidence }
        val cell = edge(corners[0], corners[1]) / N
        val near = fitted.corners.zip(corners).all { (a, b) -> edge(a, b) < cell * 0.6 }
        return if (near && fitted.confidence >= MIN_CONFIDENCE) fitted else exact
    }

    private val GRID_CORNERS = listOf(Point(0.0, 0.0), Point(15.0, 0.0), Point(15.0, 15.0), Point(0.0, 15.0))

    private fun edge(a: Point, b: Point) = kotlin.math.hypot(a.x - b.x, a.y - b.y)

    private fun finish(work: RgbImage, classes: ByteArray, start: Homography, image: RgbImage): BoardLocation {
        var grid = start
        var lines = 0.0
        for (reach in doubleArrayOf(0.35, 0.25, 0.15, 0.12)) {
            val fit = fitLines(work, grid, reach) ?: break
            grid = fit.first
            lines = fit.second
        }
        val colors = colorScore(classes, work.width, work.height, grid)
        val margin = work.width * 0.01
        val whole = GRID_CORNERS.map { grid.map(it.x, it.y) }.all {
            it.x > -margin && it.y > -margin && it.x < work.width + margin && it.y < work.height + margin
        }
        return BoardLocation(
            grid.scaled(image.width.toDouble() / work.width),
            // A grid that is partly outside the photo can't be read
            confidence = (colors + lines) / 2 * if (whole) 1.0 else 0.5,
        )
    }

    // --- Colors ---------------------------------------------------------------------------

    /** Gains for green and blue: neutral light, a warm lamp, a very warm lamp. */
    private val LIGHTS = listOf(1.0 to 1.0, 1.13 to 1.25, 1.25 to 1.55)

    private fun classify(image: RgbImage, light: Pair<Double, Double>): ByteArray {
        val green = IntArray(256) { minOf(255, (it * light.first).toInt()) }
        val blue = IntArray(256) { minOf(255, (it * light.second).toInt()) }
        return ByteArray(image.pixels.size) {
            val p = image.pixels[it]
            classify(p shr 16 and 255, green[p shr 8 and 255], blue[p and 255])
        }
    }

    private fun classify(r: Int, g: Int, b: Int): Byte {
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        if (max == 0) return NAVY
        val range = max - min
        val sat = range.toDouble() / max
        val hue = if (range == 0) 0.0 else when (max) {
            r -> (60.0 * (g - b) / range + 360) % 360
            g -> 60.0 * (b - r) / range + 120
            else -> 60.0 * (r - g) / range + 240
        }
        return when {
            hue in 130.0..222.0 && sat > 0.07 && max > 35 -> TEAL
            max < 115 && (sat < 0.3 || hue in 222.0..345.0) -> NAVY
            sat > 0.4 && (hue > 322 || hue < 10) -> RED
            sat > 0.42 && hue in 22.0..48.0 -> YELLOW
            sat > 0.35 && hue in 48.0..95.0 -> GREEN
            else -> OTHER
        }
    }

    private val EXPECTED = ByteArray(N * N) {
        when (Premium.at(it / N, it % N)) {
            Premium.None -> TEAL
            Premium.DoubleLetter -> NAVY
            Premium.TripleLetter -> RED
            Premium.DoubleWord -> YELLOW
            Premium.TripleWord -> GREEN
        }
    }

    private val SPOTS = doubleArrayOf(0.12, 0.5, 0.88)

    /** How well the premium pattern matches: the mean of plain and premium squares, 0..1. */
    private fun colorScore(classes: ByteArray, w: Int, h: Int, grid: Homography): Double {
        var plain = 0; var plainHits = 0; var premium = 0; var premiumHits = 0
        for (row in 0 until N) for (col in 0 until N) {
            val expected = EXPECTED[row * N + col]
            for (dy in SPOTS) for (dx in SPOTS) {
                val p = grid.map(col + dx, row + dy)
                val inside = p.x >= 0 && p.y >= 0 && p.x < w && p.y < h
                val hit = inside && classes[p.y.toInt() * w + p.x.toInt()] == expected
                if (expected == TEAL) { plain++; if (hit) plainHits++ } else { premium++; if (hit) premiumHits++ }
            }
        }
        return (plainHits.toDouble() / plain + premiumHits.toDouble() / premium) / 2
    }

    /** Moves the corners step by step to the best premium pattern match. */
    private fun matchColors(classes: ByteArray, w: Int, h: Int, start: Homography): Pair<Homography, Double>? {
        val corners = GRID_CORNERS.map { start.map(it.x, it.y) }.toMutableList()
        val cell = edge(corners[0], corners[2]) / (N * 1.4142)
        fun score(c: List<Point>) = Homography.fromPoints(GRID_CORNERS, c)?.let { colorScore(classes, w, h, it) } ?: 0.0

        // The whole grid may be off by a square or more: try shifts first
        val ux = Point((corners[1].x - corners[0].x) / N, (corners[1].y - corners[0].y) / N)
        val uy = Point((corners[3].x - corners[0].x) / N, (corners[3].y - corners[0].y) / N)
        val shifted = (-4..4).flatMap { i -> (-4..4).map { j ->
            corners.map { Point(it.x + (ux.x * i + uy.x * j) / 2, it.y + (ux.y * i + uy.y * j) / 2) }
        } }.maxBy(::score)
        shifted.forEachIndexed { i, p -> corners[i] = p }

        var best = score(corners)
        var step = cell * 0.5
        while (step > cell * 0.03) {
            var improved = false
            // Single corners, then pairs along an edge (stretching a side)
            for (group in MOVES) for ((dx, dy) in DIRECTIONS) {
                val trial = corners.toMutableList()
                for (i in group) trial[i] = Point(trial[i].x + dx * step, trial[i].y + dy * step)
                val s = score(trial)
                if (s > best + 1e-9) {
                    best = s
                    trial.forEachIndexed { i, p -> corners[i] = p }
                    improved = true
                }
            }
            if (!improved) step /= 2
        }
        return Homography.fromPoints(GRID_CORNERS, corners)?.let { it to best }
    }

    private val MOVES = listOf(
        listOf(0), listOf(1), listOf(2), listOf(3),
        listOf(0, 1), listOf(1, 2), listOf(2, 3), listOf(3, 0), listOf(0, 1, 2, 3),
    )
    private val DIRECTIONS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, -1 to -1, 1 to -1, -1 to 1)

    // --- Outline --------------------------------------------------------------------------

    /** Four corners around the largest teal area, clockwise from the top left. */
    private fun outline(classes: ByteArray, w: Int, h: Int): List<Point>? {
        // Bridge the grid lines so that the squares join into one area
        val gap = maxOf(2, maxOf(w, h) / 250)
        val mask = BooleanArray(w * h)
        for (y in 0 until h) {
            var last = -1000
            for (x in 0 until w) if (classes[y * w + x] == TEAL) {
                if (x - last <= gap) for (k in last + 1..x) mask[y * w + k] = true
                mask[y * w + x] = true
                last = x
            }
        }
        for (x in 0 until w) {
            var last = -1000
            for (y in 0 until h) if (classes[y * w + x] == TEAL) {
                if (y - last <= gap) for (k in last + 1..y) mask[k * w + x] = true
                last = y
            }
        }
        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        var area: IntArray? = null
        for (start in mask.indices) if (mask[start] && !seen[start]) {
            var top = 0
            var head = 0
            stack[top++] = start
            seen[start] = true
            while (head < top) {
                val i = stack[head++]
                val x = i % w
                if (x > 0 && mask[i - 1] && !seen[i - 1]) { seen[i - 1] = true; stack[top++] = i - 1 }
                if (x < w - 1 && mask[i + 1] && !seen[i + 1]) { seen[i + 1] = true; stack[top++] = i + 1 }
                if (i >= w && mask[i - w] && !seen[i - w]) { seen[i - w] = true; stack[top++] = i - w }
                if (i < w * (h - 1) && mask[i + w] && !seen[i + w]) { seen[i + w] = true; stack[top++] = i + w }
            }
            if (top > (area?.size ?: 0)) area = stack.copyOf(top)
        }
        if (area == null || area.size < w * h / 50) return null
        return quadAround(hull(area, w))
    }

    /** Convex hull, clockwise on screen (y grows downwards). */
    private fun hull(area: IntArray, w: Int): List<Point> {
        val left = HashMap<Int, Int>()
        val right = HashMap<Int, Int>()
        for (i in area) {
            val y = i / w
            val x = i % w
            left[y] = minOf(left[y] ?: x, x)
            right[y] = maxOf(right[y] ?: x, x)
        }
        val points = (left.map { Point(it.value.toDouble(), it.key.toDouble()) } +
            right.map { Point(it.value.toDouble(), it.key.toDouble()) })
            .distinct().sortedWith(compareBy({ it.x }, { it.y }))
        fun half(input: List<Point>) = ArrayList<Point>().apply {
            for (p in input) {
                while (size >= 2 && cross(this[size - 2], this[size - 1], p) <= 0) removeAt(size - 1)
                add(p)
            }
            removeAt(size - 1)
        }
        return half(points) + half(points.reversed())
    }

    private fun cross(o: Point, a: Point, b: Point) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

    /** Drops the hull edge that costs the least extra area until four are left. */
    private fun quadAround(hull: List<Point>): List<Point>? {
        val p = hull.toMutableList()
        while (p.size > 4) {
            var bestCost = Double.MAX_VALUE
            var bestIndex = -1
            var bestPoint: Point? = null
            for (i in p.indices) {
                val a = p[(i + p.size - 1) % p.size]
                val b = p[i]
                val c = p[(i + 1) % p.size]
                val d = p[(i + 2) % p.size]
                // Extend a-b and d-c until they meet
                val den = (b.x - a.x) * (d.y - c.y) - (b.y - a.y) * (d.x - c.x)
                if (den <= 1e-9) continue
                val t = ((c.x - a.x) * (d.y - c.y) - (c.y - a.y) * (d.x - c.x)) / den
                if (t < 1) continue
                val meet = Point(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                val cost = abs(cross(b, meet, c))
                if (cost < bestCost) { bestCost = cost; bestIndex = i; bestPoint = meet }
            }
            if (bestIndex < 0) return null
            p[bestIndex] = bestPoint!!
            p.removeAt((bestIndex + 1) % p.size)
        }
        if (p.size < 4) return null
        val first = p.indices.minBy { p[it].x + p[it].y }
        return List(4) { p[(first + it) % 4] }
    }

    // --- Grid lines -----------------------------------------------------------------------

    private class Hit(val x: Double, val y: Double, val vertical: Boolean, val offset: Double, var weight: Double)

    /**
     * Looks for the bright line within [reach] squares of every grid segment and moves the grid
     * onto them (robust least squares). Returns the new grid and the share of segments that fit.
     */
    private fun fitLines(image: RgbImage, grid: Homography, reach: Double): Pair<Homography, Double>? {
        val hits = ArrayList<Hit>()
        val rgb = DoubleArray(3)
        val steps = 24
        val profile = DoubleArray(2 * steps + 1)
        val shoulder = maxOf(2, (0.07 / reach * steps).toInt())
        for (vertical in listOf(true, false)) for (line in 0..N) for (cell in 0 until N) {
            var complete = true
            for (s in -steps..steps) {
                var sum = 0.0
                for (along in doubleArrayOf(0.28, 0.39, 0.5, 0.61, 0.72)) {
                    val across = line + s * reach / steps
                    val p = if (vertical) grid.map(across, cell + along) else grid.map(cell + along, across)
                    if (!image.sample(p.x, p.y, rgb)) { complete = false; break }
                    sum += minOf(rgb[0], rgb[1], rgb[2]) // white lines stand out most here
                }
                profile[s + steps] = sum / 5
            }
            if (!complete) continue
            var peak = -1
            var contrast = 0.0
            for (s in shoulder until profile.size - shoulder) {
                val c = profile[s] - maxOf(profile[s - shoulder], profile[s + shoulder])
                if (c > contrast) { contrast = c; peak = s }
            }
            if (peak < 0 || contrast < 14) continue
            // Center of the bright bump
            val floor = maxOf(profile[peak - shoulder], profile[peak + shoulder])
            var total = 0.0
            var moment = 0.0
            for (s in peak - shoulder..peak + shoulder) {
                val v = maxOf(0.0, profile[s] - floor)
                total += v
                moment += v * (s - steps)
            }
            val at = cell + 0.5
            hits += Hit(
                x = if (vertical) line.toDouble() else at,
                y = if (vertical) at else line.toDouble(),
                vertical = vertical, offset = moment / total * reach / steps, weight = 1.0,
            )
        }
        if (hits.size < 60) return null

        // Small projective correction: dx = a0 + a1 x + a2 y + x (a6 x + a7 y), dy alike
        var a = DoubleArray(8)
        fun terms(h: Hit) =
            if (h.vertical) doubleArrayOf(1.0, h.x, h.y, 0.0, 0.0, 0.0, h.x * h.x, h.x * h.y)
            else doubleArrayOf(0.0, 0.0, 0.0, 1.0, h.x, h.y, h.x * h.y, h.y * h.y)
        fun residual(h: Hit): Double { val t = terms(h); return h.offset - t.indices.sumOf { t[it] * a[it] } }
        repeat(8) {
            val system = Array(8) { DoubleArray(9) }
            for (h in hits) {
                val t = terms(h)
                for (i in 0..7) {
                    for (j in 0..7) system[i][j] += h.weight * t[i] * t[j]
                    system[i][8] += h.weight * t[i] * h.offset
                }
            }
            a = Homography.solve(system) ?: return null
            for (h in hits) { val r = residual(h) / 0.03; h.weight = 1 / (1 + r * r) }
        }
        val fits = hits.count { abs(residual(it)) < 0.05 }
        val correction = Homography(doubleArrayOf(
            1 + a[1], a[2], a[0],
            a[4], 1 + a[5], a[3],
            -a[6], -a[7], 1.0,
        ))
        return grid * correction to fits / (2.0 * (N + 1) * N)
    }
}
