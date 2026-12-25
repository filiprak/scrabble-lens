package com.scrabblelens.app.game

/** A word made by a move, with its score (premiums included). */
data class ScoredWord(val text: String, val cells: List<Cell>, val points: Int)

enum class MoveProblem {
    /** Tiles from the previous position are gone or show another letter. */
    BoardChanged,
    TooManyTiles,
    NotInLine,
    Gap,
    MissesCenter,
    TooShort,
    NotConnected,
}

sealed interface MoveResult {
    data object NoNewTiles : MoveResult

    /** [cells]: the squares to look at. */
    data class Invalid(val problem: MoveProblem, val cells: Set<Cell>) : MoveResult

    /** A legal move. [words] starts with the word along the line of the new tiles. */
    data class Play(val placed: Map<Cell, Tile>, val words: List<ScoredWord>, val bonus: Int) : MoveResult {
        val points: Int get() = words.sumOf { it.points } + bonus
    }
}

/** Compares two board positions and scores the word(s) added between them. */
object MoveAnalyzer {
    const val RACK_SIZE = 7
    const val BINGO_BONUS = 50

    fun analyze(previous: Board, next: Board, values: LetterValues = LetterValues.DEFAULT): MoveResult {
        val before = previous.tiles
        val changed = before.filter { (cell, tile) -> next[cell] != tile }.keys
        if (changed.isNotEmpty()) return MoveResult.Invalid(MoveProblem.BoardChanged, changed)

        val placed = next.tiles.filterKeys { it !in before }
        if (placed.isEmpty()) return MoveResult.NoNewTiles
        val cells = placed.keys
        fun invalid(problem: MoveProblem) = MoveResult.Invalid(problem, cells)

        if (cells.size > RACK_SIZE) return invalid(MoveProblem.TooManyTiles)
        val oneRow = cells.map { it.row }.distinct().size == 1
        val oneCol = cells.map { it.col }.distinct().size == 1
        if (!oneRow && !oneCol) return invalid(MoveProblem.NotInLine)

        // A single tile belongs to both directions: its main word is the longer one
        val across = when {
            cells.size > 1 -> oneRow
            else -> cells.single().let { line(next, it, true).size >= line(next, it, false).size }
        }
        val main = line(next, cells.first(), across)
        if (!main.containsAll(cells)) return invalid(MoveProblem.Gap)

        if (before.isEmpty()) {
            if (Board.CENTER !in cells) return invalid(MoveProblem.MissesCenter)
            if (cells.size < 2) return invalid(MoveProblem.TooShort)
        }

        val wordCells = buildList {
            if (main.size > 1) add(main)
            cells.sortedWith(compareBy({ it.row }, { it.col })).forEach { cell ->
                line(next, cell, !across).takeIf { it.size > 1 }?.let(::add)
            }
        }
        if (before.isNotEmpty() && wordCells.none { word -> word.any { it in before } }) {
            return invalid(MoveProblem.NotConnected)
        }
        return MoveResult.Play(
            placed = placed,
            words = wordCells.map { score(next, it, cells, values) },
            bonus = if (cells.size == RACK_SIZE) BINGO_BONUS else 0,
        )
    }

    /** The unbroken run of tiles through [cell]. */
    private fun line(board: Board, cell: Cell, across: Boolean): List<Cell> {
        val dr = if (across) 0 else 1
        val dc = if (across) 1 else 0
        var row = cell.row
        var col = cell.col
        while (board[row - dr, col - dc] != null) { row -= dr; col -= dc }
        return buildList {
            while (board[row, col] != null) { add(Cell(row, col)); row += dr; col += dc }
        }
    }

    /** Premium squares count only under the tiles placed in this move. */
    private fun score(board: Board, word: List<Cell>, placed: Set<Cell>, values: LetterValues): ScoredWord {
        var sum = 0
        var factor = 1
        val text = StringBuilder()
        for (cell in word) {
            val tile = board[cell]!!
            text.append(tile.letter)
            val premium = if (cell in placed) Premium.at(cell.row, cell.col) else Premium.None
            sum += values.points(tile) * premium.letterFactor
            factor *= premium.wordFactor
        }
        return ScoredWord(text.toString(), word, sum * factor)
    }
}
