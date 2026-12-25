package com.scrabblelens.app.game

import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveFinderTest {
    private fun lexicon(): Lexicon =
        listOf("src/main/assets/words.bin", "app/src/main/assets/words.bin").map(::File).first { it.exists() }
            .inputStream().let(::Lexicon)

    private val words = lexicon()
    private val finder = MoveFinder(words)
    private val bajki = "BAJKI".foldIndexed(Board.EMPTY) { i, board, c -> board.with(Cell(7, 5 + i), Tile(c)) }

    private fun Board.play(move: Suggestion) = move.placed.entries.fold(this) { b, (cell, tile) -> b.with(cell, tile) }

    @Test
    fun knowsPolishWordsWithTheirForms() {
        for (word in listOf("BAJKI", "KOT", "ŹDŹBŁO", "ŻÓŁWIOM", "GŻEGŻÓŁKA")) assertTrue(word, word in words)
        for (word in listOf("BAJKIŃ", "KOTT", "K", "ŹDŹB", "WARSZAWA")) assertFalse(word, word in words)
    }

    @Test
    fun firstMoveCoversTheCenterAndUsesTheBonus() {
        val best = finder.find(Board.EMPTY, "ŻÓŁWIOM".toList()).first()
        assertEquals("ŻÓŁWIOM", best.word)
        assertTrue(Board.CENTER in best.placed)
        assertTrue(best.points > 50)
    }

    @Test
    fun nothingToFindIsAnEmptyList() {
        assertEquals(emptyList<Suggestion>(), finder.find(Board.EMPTY, listOf('Ż', 'Ź')))
        assertEquals(emptyList<Suggestion>(), finder.find(bajki, emptyList()))
    }

    /** Plays whole games with the best moves; each suggestion must be legal and scored alike. */
    @Test
    fun everySuggestionIsLegalAndScoredLikeAMove() {
        val counts = "A9Ą1B2C3Ć1D3E7Ę1F1G2H2I8J2K3L3Ł2M3N5Ń1O6Ó1P3R4S4Ś1T3U2W4Y4Z5Ź1Ż1?2".chunked(2)
        val values = LetterValues.DEFAULT.with('Ź', 7)
        var played = 0
        for (seed in 1..6) {
            val random = Random(seed)
            val bag = counts.flatMap { s -> List(s[1].digitToInt()) { s[0] } }.shuffled(random).toMutableList()
            val rack = ArrayList<Char>()
            var board = Board.EMPTY
            while (true) {
                while (rack.size < 7 && bag.isNotEmpty()) rack += bag.removeAt(0)
                val moves = finder.find(board, rack, values)
                assertEquals(moves.sortedByDescending { it.points }, moves)
                for (move in moves) {
                    val result = MoveAnalyzer.analyze(board, board.play(move), values) as MoveResult.Play
                    assertEquals("$move", result.points, move.points)
                    assertTrue(result.words.all { it.text in words })
                    assertTrue(move.word in result.words.map { it.text })
                    val used = move.placed.values.map { if (it.blank) Rack.BLANK else it.letter }
                    assertTrue(used.groupBy { it }.all { (c, n) -> rack.count { it == c } >= n.size })
                }
                val move = moves.firstOrNull() ?: break
                move.placed.values.forEach { rack.remove(if (it.blank) Rack.BLANK else it.letter) }
                board = board.play(move)
            }
            played += board.tiles.size
        }
        // A rack without vowels may end a game early, but not all of them
        assertTrue(played > 400)
    }

    /** Compares with trying every arrangement of a small rack on every square. */
    @Test
    fun noBetterMoveIsMissed() {
        val rack = "OTĄ".toList()
        val board = bajki.with(Cell(8, 8), Tile('O')).with(Cell(9, 8), Tile('T'))
        val orders = rack.indices.flatMap { a -> rack.indices.filter { it != a }.flatMap { b ->
            listOf(listOf(rack[a]), listOf(rack[a], rack[b])) + rack.indices.filter { it != a && it != b }.map { c ->
                listOf(rack[a], rack[b], rack[c])
            }
        } }.toSet()
        val all = HashMap<Map<Cell, Tile>, Int>()
        for (order in orders) for (row in 0..14) for (col in 0..14) for (across in listOf(true, false)) {
            var r = row
            var c = col
            val placed = LinkedHashMap<Cell, Tile>()
            for (letter in order) {
                while (board[r, c] != null) if (across) c++ else r++
                if (r > 14 || c > 14) break
                placed[Cell(r, c)] = Tile(letter)
                if (across) c++ else r++
            }
            if (placed.size < order.size) continue
            val next = placed.entries.fold(board) { b, (cell, tile) -> b.with(cell, tile) }
            val move = MoveAnalyzer.analyze(board, next) as? MoveResult.Play ?: continue
            if (move.words.all { it.text in words }) all[placed] = move.points
        }
        val found = finder.find(board, rack, limit = 100_000).associate { it.placed to it.points }
        assertTrue(all.size > 10)
        assertEquals(all, found)
    }
}
