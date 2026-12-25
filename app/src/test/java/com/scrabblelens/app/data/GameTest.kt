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
    fun savedGamesAreRestored() {
        assertEquals(game, Game.fromJson(game.toJson()))
        assertNull(Game.fromJson("{}"))
    }
}
