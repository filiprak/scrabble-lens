package com.scrabblelens.app.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveAnalyzerTest {
    /** Lowercase letters are blanks. */
    private fun Board.put(word: String, at: String, down: Boolean = false): Board {
        var board = this
        val row = at[0] - 'A'
        val col = at.drop(1).toInt() - 1
        word.forEachIndexed { i, c ->
            val cell = if (down) Cell(row + i, col) else Cell(row, col + i)
            board = board.with(cell, Tile(c.uppercaseChar(), blank = c.isLowerCase()))
        }
        return board
    }

    private fun play(before: Board, after: Board) = MoveAnalyzer.analyze(before, after) as MoveResult.Play
    private fun problem(before: Board, after: Board) = (MoveAnalyzer.analyze(before, after) as MoveResult.Invalid).problem

    private val bajki = Board.EMPTY.put("BAJKI", "H6")

    @Test
    fun firstWordIsDoubledByTheCenter() {
        val move = play(Board.EMPTY, bajki)
        assertEquals(listOf("BAJKI"), move.words.map { it.text })
        assertEquals((3 + 1 + 3 + 2 + 1) * 2, move.points)
    }

    @Test
    fun usedPremiumsDoNotCountAgain() {
        // BAJKI -> BAJKIŃ: the center was used by the first move
        assertEquals(10 + 7, play(bajki, bajki.put("Ń", "H11")).points)
    }

    @Test
    fun crossWordsCountTheirOwnPremiums() {
        // KOT down from the K of BAJKI: O on I9 (double letter), T on J9
        val kot = play(bajki, bajki.put("OT", "I9", down = true))
        assertEquals(listOf("KOT" to 2 + 1 * 2 + 2), kot.words.map { it.text to it.points })
        // OSA under B-A-J: O on I6, S on I7 (double letter), A on I8, each with a cross word
        val osa = play(bajki, bajki.put("OSA", "I6"))
        assertEquals(
            listOf("OSA" to 1 + 2 + 1, "BO" to 3 + 1, "AS" to 1 + 2, "JA" to 3 + 1),
            osa.words.map { it.text to it.points },
        )
        assertEquals(4 + 4 + 3 + 4, osa.points)
    }

    @Test
    fun oneTileCanMakeTwoWords() {
        val board = bajki.put("OT", "I9", down = true)
        val move = play(board, board.put("O", "I10"))
        assertEquals(setOf("OO", "IO"), move.words.map { it.text }.toSet())
    }

    @Test
    fun blanksAreWorthNothing() {
        assertEquals((3 + 0 + 3 + 2 + 1) * 2, play(Board.EMPTY, Board.EMPTY.put("BaJKI", "H6")).points)
    }

    @Test
    fun wordPremiumsMultiplyAndSevenTilesGetTheBonus() {
        val before = bajki.put("OT", "I9", down = true)
        // 8 letters along row O would need more; a 7-tile word down column 11 joined to BAJKI
        val after = before.put("Ń", "H11").put("ZAMIAS", "B11", down = true)
        val move = play(before, after)
        assertEquals(50, move.bonus)
        // ZAMIASŃ: E11 doubles the word
        assertEquals((1 + 1 + 2 + 1 + 1 + 1 + 7) * 2, move.words.first { it.text == "ZAMIASŃ" }.points)
        assertEquals(17, move.words.first { it.text == "BAJKIŃ" }.points)
    }

    @Test
    fun illegalMovesAreExplained() {
        assertEquals(MoveProblem.MissesCenter, problem(Board.EMPTY, Board.EMPTY.put("KOT", "A1")))
        assertEquals(MoveProblem.TooShort, problem(Board.EMPTY, Board.EMPTY.put("O", "H8")))
        assertEquals(MoveProblem.NotConnected, problem(bajki, bajki.put("KOT", "A1")))
        assertEquals(MoveProblem.Gap, problem(bajki, bajki.put("K", "H11").put("T", "H13")))
        assertEquals(MoveProblem.NotInLine, problem(bajki, bajki.put("K", "H11").put("T", "I6")))
        assertEquals(MoveProblem.BoardChanged, problem(bajki, bajki.with(Cell(7, 5), null)))
        assertEquals(MoveProblem.TooManyTiles, problem(Board.EMPTY, Board.EMPTY.put("KOTKOTKO", "H5")))
        assertTrue(MoveAnalyzer.analyze(bajki, bajki) is MoveResult.NoNewTiles)
    }

    @Test
    fun premiumLayoutMatchesTheBoard() {
        val all = (0 until 225).map { Premium.at(it / 15, it % 15) }
        assertEquals(8, all.count { it == Premium.TripleWord })
        assertEquals(17, all.count { it == Premium.DoubleWord }) // with the center
        assertEquals(12, all.count { it == Premium.TripleLetter })
        assertEquals(24, all.count { it == Premium.DoubleLetter })
    }

    @Test
    fun boardsSurviveSaving() {
        val board = bajki.put("oŹ", "I9", down = true)
        assertEquals(board, Board.decode(board.encode()))
        assertNull(Board.decode("X"))
    }

    @Test
    fun changedLetterValuesAreUsed() {
        val values = LetterValues.DEFAULT.with('B', 4).with('A', 0)
        val board = Board.EMPTY.put("BAJkI", "H6") // the blank K stays at 0
        assertEquals((4 + 0 + 3 + 0 + 1) * 2, (MoveAnalyzer.analyze(Board.EMPTY, board, values) as MoveResult.Play).points)
        assertEquals(values, LetterValues.decode(values.encode()))
        assertEquals(LetterValues.DEFAULT, values.with('B', 3).with('A', 1))
        assertEquals(LetterValues.DEFAULT, LetterValues.decode("X5 Ź F999"))
    }

    @Test
    fun everyLetterHasItsPoints() {
        assertEquals(32, Letters.ALPHABET.length)
        // The point total of the 98 letter tiles, from the distribution printed on the board
        val counts = "A9Ą1B2C3Ć1D3E7Ę1F1G2H2I8J2K3L3Ł2M3N5Ń1O6Ó1P3R4S4Ś1T3U2W4Y4Z5Ź1Ż1".chunked(2)
        assertEquals(98, counts.sumOf { it[1].digitToInt() })
        counts.forEach { Letters.points(it[0]) }
        assertEquals(9, Letters.points('Ź'))
        assertEquals(5, Letters.points('F'))
    }
}
