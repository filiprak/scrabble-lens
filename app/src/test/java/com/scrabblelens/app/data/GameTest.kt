package com.scrabblelens.app.data

import com.scrabblelens.app.game.Board
import com.scrabblelens.app.game.Cell
import com.scrabblelens.app.game.MoveAnalyzer
import com.scrabblelens.app.game.MoveResult
import com.scrabblelens.app.game.Tile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameTest {
    private val board = "ŻóŁW".foldIndexed(Board.EMPTY) { i, b, c ->
        b.with(Cell(7, 6 + i), Tile(c.uppercaseChar(), blank = c.isLowerCase()))
    }
    private val game = Game(listOf("Ola", "Jan"))
        .play(board, MoveAnalyzer.analyze(Board.EMPTY, board) as MoveResult.Play)

    @Test
    fun turnsAlternateAndUndoRestoresTheBoard() {
        assertEquals(1, game.currentPlayer)
        assertEquals((5 + 0 + 3 + 1) * 2, game.score(0))
        assertEquals(0, game.score(1))
        assertEquals(board, game.pass().board)
        assertEquals(Board.EMPTY, game.pass().undo().undo().board)
    }

    @Test
    fun gameCanStartInTheMiddle() {
        val joined = Game(
            listOf("Ola", "Jan", "Ewa"), startBoard = board, startScores = listOf(120, 95, 101), firstPlayer = 1,
        )
        assertEquals(1, joined.currentPlayer)
        assertEquals(listOf(120, 95, 101), joined.players.indices.map(joined::score))

        // ŻÓŁW on H7-H10 gets a Y: only the new word counts, and it counts for Jan
        val next = joined.board.with(Cell(7, 10), Tile('Y'))
        val move = MoveAnalyzer.analyze(joined.board, next) as MoveResult.Play
        assertEquals(5 + 0 + 3 + 1 + 2, move.points)
        val after = joined.play(next, move)
        assertEquals(listOf(120, 95 + 11, 101), after.players.indices.map(after::score))
        assertEquals(2, after.currentPlayer)
        assertEquals(board, after.boardBefore)
        assertEquals(joined, after.undo())
        assertEquals(after, Game.fromJson(after.toJson()))
    }

    @Test
    fun roundsFormAScoreTable() {
        val joined = Game(listOf("Ola", "Jan", "Ewa"), firstPlayer = 1)
        assertEquals(emptyList<List<Turn?>>(), joined.rounds())
        val turns = List(4) { Turn(Board.EMPTY, listOf("KOT"), it) }
        // Jan starts, so Ola has no turn in the first round, and Ewa none yet in the third
        assertEquals(
            listOf(listOf(null, 0, 1), listOf(2, 3, null)),
            joined.copy(turns = turns).rounds().map { row -> row.map { it?.points } },
        )
    }

    @Test
    fun gamesFromOlderVersionsStillOpen() {
        val old = """{"players":["Ola","Jan"],"turns":[{"board":"${board.encode()}","words":["ŻÓŁW"],"points":18}]}"""
        assertEquals(game, Game.fromJson(old))
    }

    @Test
    fun savedGamesAreRestored() {
        assertEquals(game, Game.fromJson(game.toJson()))
        assertNull(Game.fromJson("{}"))
    }
}
