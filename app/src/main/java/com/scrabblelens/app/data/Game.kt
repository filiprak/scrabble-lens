package com.scrabblelens.app.data

import com.scrabblelens.app.game.Board
import com.scrabblelens.app.game.MoveResult
import org.json.JSONArray
import org.json.JSONObject

/** One turn; a pass (or a tile exchange) has no words. [board] is the position after it. */
data class Turn(val board: Board, val words: List<String>, val points: Int)

/** Players take turns in order, so turn number i belongs to player i % players. */
data class Game(val players: List<String>, val turns: List<Turn> = emptyList()) {
    val board: Board get() = turns.lastOrNull()?.board ?: Board.EMPTY
    val currentPlayer: Int get() = turns.size % players.size

    fun score(player: Int): Int = turns.filterIndexed { i, _ -> i % players.size == player }.sumOf { it.points }

    fun play(next: Board, move: MoveResult.Play) = copy(turns = turns + Turn(next, move.words.map { it.text }, move.points))
    fun pass() = copy(turns = turns + Turn(board, emptyList(), 0))
    fun undo() = copy(turns = turns.dropLast(1))

    fun toJson(): String = JSONObject()
        .put("players", JSONArray(players))
        .put("turns", JSONArray(turns.map {
            JSONObject().put("board", it.board.encode()).put("words", JSONArray(it.words)).put("points", it.points)
        }))
        .toString()

    companion object {
        /** Null if [json] isn't a saved game. */
        fun fromJson(json: String): Game? = runCatching {
            val root = JSONObject(json)
            val players = root.getJSONArray("players").let { a -> List(a.length()) { a.getString(it) } }
            require(players.isNotEmpty())
            val turns = root.getJSONArray("turns").let { a ->
                List(a.length()) { i ->
                    val turn = a.getJSONObject(i)
                    val words = turn.getJSONArray("words")
                    Turn(
                        requireNotNull(Board.decode(turn.getString("board"))),
                        List(words.length()) { words.getString(it) },
                        turn.getInt("points"),
                    )
                }
            }
            Game(players, turns)
        }.getOrNull()
    }
}
