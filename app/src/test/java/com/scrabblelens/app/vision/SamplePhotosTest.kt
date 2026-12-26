package com.scrabblelens.app.vision

import com.scrabblelens.app.game.Board
import com.scrabblelens.app.game.Cell
import com.scrabblelens.app.game.LetterValues
import com.scrabblelens.app.game.Lexicon
import com.scrabblelens.app.game.MoveAnalyzer
import com.scrabblelens.app.game.MoveResult
import com.scrabblelens.app.game.Tile
import com.scrabblelens.app.scan.Review
import java.io.File
import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The whole way from real photos of the board to the points. */
class SamplePhotosTest {
    private fun asset(name: String) =
        listOf("src/main/assets/$name", "app/src/main/assets/$name").map(::File).first { it.exists() }.inputStream()

    private val reader by lazy { BoardReader(LetterReader(asset("letters.bin"))) }
    private val lexicon by lazy { Lexicon(asset("words.bin")) }

    private fun review(previous: Board, comparison: BoardComparison) =
        Review.of(previous, comparison, LetterValues.DEFAULT, lexicon)

    private fun photo(name: String): RgbImage {
        // ImageIO isn't in android.jar, which these tests compile against
        val stream = checkNotNull(javaClass.getResourceAsStream("/$name"))
        val image = Class.forName("javax.imageio.ImageIO").getMethod("read", InputStream::class.java).invoke(null, stream)
        val type = Class.forName("java.awt.image.BufferedImage")
        val w = type.getMethod("getWidth").invoke(image) as Int
        val h = type.getMethod("getHeight").invoke(image) as Int
        val int = Int::class.javaPrimitiveType
        val pixels = type.getMethod("getRGB", int, int, int, int, IntArray::class.java, int, int)
            .invoke(image, 0, 0, w, h, null, 0, w) as IntArray
        return RgbImage(w, h, pixels)
    }

    private fun RgbImage.quarterTurn() =
        RgbImage(height, width, IntArray(pixels.size) { i -> pixels[(height - 1 - i % height) * width + i / height] })

    private fun scan(image: RgbImage, previous: Board): BoardComparison {
        val location = checkNotNull(BoardLocator.locate(image))
        assertTrue("confidence ${location.confidence}", location.confidence > 0.8)
        return compareBoards(previous, reader.read(image, location, previous))
    }

    private val bajki = "BAJKI".foldIndexed(Board.EMPTY) { i, board, c -> board.with(Cell(7, 5 + i), Tile(c)) }

    @Test
    fun emptyBoardHasNoTiles() {
        assertEquals(Board.EMPTY, scan(photo("board-empty.jpg"), Board.EMPTY).next)
    }

    @Test
    fun newWordIsReadAndScored() {
        val result = scan(photo("board-bajki.jpg"), Board.EMPTY)
        assertEquals(bajki, result.next)
        assertTrue(result.blanks.isEmpty())
        val move = MoveAnalyzer.analyze(Board.EMPTY, result.next) as MoveResult.Play
        assertEquals(listOf("BAJKI"), move.words.map { it.text })
        assertEquals(20, move.points)
    }

    @Test
    fun onlyClearMovesCountByThemselves() {
        val clear = scan(photo("board-bajki.jpg"), Board.EMPTY)
        assertTrue(review(Board.EMPTY, clear).isCertain)

        val cell = Cell(7, 5)
        val doubtful = clear.copy(added = clear.added + (cell to TileReading('B', 0.6)))
        assertEquals(setOf(cell), review(Board.EMPTY, doubtful).uncertain)
        assertFalse(review(Board.EMPTY, doubtful).isCertain)
        // The user looked at it
        assertTrue(review(Board.EMPTY, doubtful).withTile(cell, Tile('B')).isCertain)
        // Misread as a word that doesn't exist: it can be confirmed, but only by the user
        val unknown = review(Board.EMPTY, clear).withTile(cell, Tile('Ż'))
        assertEquals(listOf("ŻAJKI"), unknown.unknownWords)
        assertTrue(unknown.canConfirm)
        assertFalse(unknown.isCertain)
        // A blank waits for its letter; tiles that disappeared and photos without news are odd
        assertFalse(review(Board.EMPTY, clear.copy(blanks = setOf(cell))).isCertain)
        assertFalse(review(bajki, scan(photo("board-empty.jpg"), bajki)).isCertain)
        assertFalse(review(bajki, scan(photo("board-bajki.jpg"), bajki)).isCertain)
    }

    @Test
    fun cutOffBoardIsNotTrusted() {
        val full = photo("board-empty.jpg")
        val top = RgbImage(full.width, 1100, full.pixels.copyOf(full.width * 1100))
        assertTrue((BoardLocator.locate(top)?.confidence ?: 0.0) < BoardLocator.MIN_CONFIDENCE)
    }

    @Test
    fun boardMayBeTurned() {
        var image = photo("board-bajki.jpg")
        repeat(3) {
            image = image.quarterTurn()
            assertEquals(bajki, scan(image, Board.EMPTY).next)
        }
    }

    @Test
    fun onlyTheDifferenceToThePreviousBoardCounts() {
        val baj = bajki.with(Cell(7, 8), null).with(Cell(7, 9), null)
        assertEquals(setOf(Cell(7, 8), Cell(7, 9)), scan(photo("board-bajki.jpg"), baj).added.keys)
        assertEquals(MoveResult.NoNewTiles, MoveAnalyzer.analyze(bajki, scan(photo("board-bajki.jpg"), bajki).next))
        // Tiles the camera doesn't see stay, and are reported
        val gone = scan(photo("board-empty.jpg"), bajki)
        assertEquals(bajki, gone.next)
        assertEquals(bajki.tiles.keys, gone.missing)
    }

    @Test
    fun roughCornersAreRefined() {
        val image = photo("board-bajki.jpg")
        val exact = checkNotNull(BoardLocator.locate(image)).corners.sortedBy { it.x + it.y * 1000 }
        val rough = listOf(Point(225.0, 520.0), Point(1475.0, 495.0), Point(1500.0, 1775.0), Point(190.0, 1800.0))
        val refined = checkNotNull(BoardLocator.refine(image, rough)).corners.sortedBy { it.x + it.y * 1000 }
        exact.zip(refined).forEach { (a, b) ->
            assertEquals(a.x, b.x, 4.0)
            assertEquals(a.y, b.y, 4.0)
        }
    }
}
