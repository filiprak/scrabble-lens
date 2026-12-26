package com.scrabblelens.app.data

import com.scrabblelens.app.game.Board
import com.scrabblelens.app.game.MoveResult
import org.json.JSONArray
import org.json.JSONObject

/** One turn; a pass (or a tile exchange) has no words. [board] is the position after it. */
data class Turn(val board: Board, val words: List<String>, val points: Int)

/**
 * Players take turns in order, starting with [firstPlayer]. A game joined in the middle starts
 * from [startBoard] with the points in [startScores] (one per player).
 */
data class Game(
    val players: List<String>,
    val turns: List<Turn> = emptyList(),
    val startBoard: Board = Board.EMPTY,
    val startScores: List<Int> = players.map { 0 },
    val firstPlayer: Int = 0,
) {
    val board: Board get() = turns.lastOrNull()?.board ?: startBoard
    /** The position before the last turn. */
    val boardBefore: Board get() = turns.getOrNull(turns.size - 2)?.board ?: startBoard
    val currentPlayer: Int get() = playerOf(turns.size)

    /** Who played turn number [turn]. */
    fun playerOf(turn: Int): Int = (firstPlayer + turn) % players.size

    fun score(player: Int): Int =
        startScores[player] + turns.filterIndexed { i, _ -> playerOf(i) == player }.sumOf { it.points }

    /**
     * The turns as a score table: a row per round, with a place for each player. A place is null
     * if the player hasn't played in that round (yet).
     */
    fun rounds(): List<List<Turn?>> {
        val places = List<Turn?>(firstPlayer) { null } + turns
        return places.chunked(players.size) { row -> List(players.size) { row.getOrNull(it) } }
            .takeIf { turns.isNotEmpty() }.orEmpty()
    }

    fun play(next: Board, move: MoveResult.Play) = copy(turns = turns + Turn(next, move.words.map { it.text }, move.points))
    fun pass() = copy(turns = turns + Turn(board, emptyList(), 0))
    fun undo() = copy(turns = turns.dropLast(1))

    fun toJson(): String = JSONObject()
        .put("players", JSONArray(players))
        .put("startBoard", startBoard.encode())
        .put("startScores", JSONArray(startScores))
        .put("firstPlayer", firstPlayer)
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
            // Games saved before version 1.1.0 have no start fields
            val scores = root.optJSONArray("startScores")?.let { a -> List(a.length()) { a.getInt(it) } }
                ?: players.map { 0 }
            require(scores.size == players.size)
            Game(
                players = players,
                turns = turns,
                startBoard = if (root.has("startBoard")) requireNotNull(Board.decode(root.getString("startBoard"))) else Board.EMPTY,
                startScores = scores,
                firstPlayer = root.optInt("firstPlayer", 0).coerceIn(players.indices),
            )
        }.getOrNull()
    }
}
