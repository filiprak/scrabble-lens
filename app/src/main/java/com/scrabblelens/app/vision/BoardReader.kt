package com.scrabblelens.app.vision

import com.scrabblelens.app.game.Board
import com.scrabblelens.app.game.Cell
import com.scrabblelens.app.game.Letters
import com.scrabblelens.app.game.Tile
import kotlin.math.abs
import kotlin.math.ln

/** What the camera saw on one square. [letter] is null for a tile without a letter (a blank). */
data class TileReading(val letter: Char?, val confidence: Double)

/** Tiles seen in a photo, in the board's own orientation (A1 at the top left). */
data class BoardReading(val tiles: Map<Cell, TileReading>, val grid: Homography)

/** Reads which squares hold tiles, and their letters. */
class BoardReader(private val letters: LetterReader) {
    /**
     * [previous] is the position before the move: it helps to tell which way the board is turned.
     */
    fun read(image: RgbImage, location: BoardLocation, previous: Board): BoardReading {
        val probabilities = tileCells(image, location.grid).associateWith { cell ->
            val crop = crop(image, location.grid, cell)
            var turned = crop
            List(4) { turn ->
                if (turn > 0) turned = quarterTurn(turned)
                letters.read(turned)
            }
        }
        val turn = (0..3).maxBy { orientationScore(probabilities, it, previous) }
        return BoardReading(
            tiles = probabilities.entries.associate { (cell, p) -> turnCell(cell, turn) to reading(p[turn]) },
            grid = location.grid * TURNS[turn],
        )
    }

    private fun reading(p: FloatArray): TileReading {
        val best = (0..LetterReader.BLANK).maxBy { p[it] }
        val letter = if (best == LetterReader.BLANK) null else Letters.ALPHABET[best]
        return TileReading(letter, p[best].toDouble())
    }

    private fun orientationScore(tiles: Map<Cell, List<FloatArray>>, turn: Int, previous: Board): Double {
        val known = previous.tiles
        val turned = tiles.entries.associate { (cell, p) -> turnCell(cell, turn) to p[turn] }
        val letters = turned.entries.sumOf { (cell, p) ->
            val tile = known[cell]
            val seen = if (tile == null || tile.blank) (0 until LetterReader.TURNED).maxOf { p[it] }
            else p[Letters.ALPHABET.indexOf(tile.letter)]
            ln(seen + 1e-4)
        }
        return letters - 8.0 * known.keys.count { it !in turned }
    }

    /** Squares covered by something as white as the grid lines. */
    private fun tileCells(image: RgbImage, grid: Homography): List<Cell> {
        // Flat view of the grid with half a square around it
        val side = (N + 1) * FLAT
        val flat = Array(3) { DoubleArray(side * side) }
        val rgb = DoubleArray(3)
        for (y in 0 until side) for (x in 0 until side) {
            val p = grid.map((x + 0.5) / FLAT - 0.5, (y + 0.5) / FLAT - 0.5)
            if (image.sample(p.x, p.y, rgb)) for (c in 0..2) flat[c][y * side + x] = rgb[c]
        }
        val half = FLAT / 2
        return (0 until N * N).map { Cell(it / N, it % N) }.filter { (row, col) ->
            // White under the local light: the brightest pixels in this square and those around
            val around = ArrayList<Int>()
            for (y in maxOf(0, half + (row - 1) * FLAT) until minOf(side, half + (row + 2) * FLAT)) {
                for (x in maxOf(0, half + (col - 1) * FLAT) until minOf(side, half + (col + 2) * FLAT)) {
                    around += y * side + x
                }
            }
            around.sortByDescending { i -> minOf(flat[0][i], flat[1][i], flat[2][i]) }
            val brightest = around.subList(around.size / 100, around.size / 25)
            val white = DoubleArray(3) { c -> maxOf(1.0, brightest.sumOf { flat[c][it] } / brightest.size) }

            var count = 0
            var hits = 0
            val margin = FLAT / 5
            for (y in half + row * FLAT + margin until half + (row + 1) * FLAT - margin) {
                for (x in half + col * FLAT + margin until half + (col + 1) * FLAT - margin) {
                    val i = y * side + x
                    val r = flat[0][i] / white[0]
                    val g = flat[1][i] / white[1]
                    val b = flat[2][i] / white[2]
                    count++
                    if (minOf(r, g, b) > 0.68 && maxOf(r, g, b) - minOf(r, g, b) < 0.2) hits++
                }
            }
            white.min() > 50 && hits > count * 0.5
        }
    }

    private fun crop(image: RgbImage, grid: Homography, cell: Cell): FloatArray {
        val size = LetterReader.SIZE
        // As many samples per output pixel as the photo has pixels, so that nothing is skipped
        val a = grid.map(cell.col.toDouble(), cell.row.toDouble())
        val b = grid.map(cell.col + 1.0, cell.row + 1.0)
        val pixels = maxOf(abs(a.x - b.x), abs(a.y - b.y)) * LetterReader.SPAN / size
        val n = pixels.toInt().coerceIn(1, 7) + 1
        val rgb = DoubleArray(3)
        return FloatArray(size * size) { i ->
            var sum = 0.0
            for (sy in 0 until n) for (sx in 0 until n) {
                val x = cell.col + 0.5 + ((i % size + (sx + 0.5) / n) / size - 0.5) * LetterReader.SPAN
                val y = cell.row + 0.5 + ((i / size + (sy + 0.5) / n) / size - 0.5) * LetterReader.SPAN
                val p = grid.map(x, y)
                if (image.sample(p.x, p.y, rgb)) sum += 0.3 * rgb[0] + 0.59 * rgb[1] + 0.11 * rgb[2]
            }
            (sum / (n * n) / 255).toFloat()
        }
    }

    companion object {
        private const val N = Board.SIZE
        private const val FLAT = 20

        /** Turns a crop a quarter clockwise. */
        internal fun quarterTurn(crop: FloatArray): FloatArray {
            val n = LetterReader.SIZE
            return FloatArray(crop.size) { i -> crop[(n - 1 - i % n) * n + i / n] }
        }

        /** Where [cell] ends up after [turn] clockwise quarter turns of the board. */
        internal fun turnCell(cell: Cell, turn: Int): Cell =
            (0 until turn).fold(cell) { (row, col), _ -> Cell(col, N - 1 - row) }

        /** Maps turned grid coordinates back to the unturned ones: (x, y) -> (y, 15 - x). */
        private val TURNS: List<Homography> = run {
            val back = Homography(doubleArrayOf(0.0, 1.0, 0.0, -1.0, 0.0, N.toDouble(), 0.0, 0.0, 1.0))
            generateSequence(Homography(doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))) { it * back }
                .take(4).toList()
        }
    }
}

/** The next position as seen by the camera, and what did not match the previous one. */
data class BoardComparison(
    val next: Board,
    /** New tiles, with how sure the reading is. */
    val added: Map<Cell, TileReading>,
    /** New tiles without a letter: the user has to say what the blank stands for. */
    val blanks: Set<Cell>,
    /** Tiles of the previous position that the camera did not see. */
    val missing: Set<Cell>,
    /** Tiles of the previous position that now clearly look like another letter. */
    val different: Map<Cell, Char>,
)

/**
 * Compares the previous position with a new photo. Tiles don't leave the board, so the previous
 * ones are kept as they were confirmed; whatever contradicts them is reported.
 */
fun compareBoards(previous: Board, reading: BoardReading): BoardComparison {
    val known = previous.tiles
    val added = reading.tiles.filterKeys { it !in known }
    var next = previous
    for ((cell, tile) in added) if (tile.letter != null) next = next.with(cell, Tile(tile.letter))
    return BoardComparison(
        next = next,
        added = added,
        blanks = added.filterValues { it.letter == null }.keys,
        missing = known.keys - reading.tiles.keys,
        different = buildMap {
            for ((cell, tile) in known) {
                val seen = reading.tiles[cell] ?: continue
                if (seen.letter != null && !tile.blank && seen.letter != tile.letter && seen.confidence > 0.9) {
                    put(cell, seen.letter)
                }
            }
        },
    )
}
