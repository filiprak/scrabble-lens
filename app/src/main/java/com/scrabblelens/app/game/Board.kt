package com.scrabblelens.app.game

/** A tile on the board. A [blank] stands for [letter] but is worth nothing. */
data class Tile(val letter: Char, val blank: Boolean = false) {
    val points: Int get() = if (blank) 0 else Letters.points(letter)
}

/** A square: rows A..O and columns 1..15 on the board, both counted from 0 here. */
data class Cell(val row: Int, val col: Int) {
    val name: String get() = "${'A' + row}${col + 1}"
}

enum class Premium(val letterFactor: Int = 1, val wordFactor: Int = 1) {
    None,
    DoubleLetter(letterFactor = 2),
    TripleLetter(letterFactor = 3),
    DoubleWord(wordFactor = 2),
    TripleWord(wordFactor = 3);

    companion object {
        // One quarter with the middle lines; the rest is its mirror image
        private val QUARTER = listOf(
            "W..l...W",
            ".w...L..",
            "..w...l.",
            "l..w...l",
            "....w...",
            ".L...L..",
            "..l...l.",
            "W..l...w",
        )

        fun at(row: Int, col: Int): Premium =
            when (QUARTER[minOf(row, Board.SIZE - 1 - row)][minOf(col, Board.SIZE - 1 - col)]) {
                'l' -> DoubleLetter
                'L' -> TripleLetter
                'w' -> DoubleWord
                'W' -> TripleWord
                else -> None
            }
    }
}

/** An immutable board position. */
class Board private constructor(private val cells: List<Tile?>) {
    operator fun get(row: Int, col: Int): Tile? =
        if (row in 0 until SIZE && col in 0 until SIZE) cells[row * SIZE + col] else null

    operator fun get(cell: Cell): Tile? = get(cell.row, cell.col)

    fun with(cell: Cell, tile: Tile?): Board =
        Board(cells.toMutableList().also { it[cell.row * SIZE + cell.col] = tile })

    val tiles: Map<Cell, Tile>
        get() = buildMap {
            cells.forEachIndexed { i, tile -> if (tile != null) put(Cell(i / SIZE, i % SIZE), tile) }
        }

    val isEmpty: Boolean get() = cells.all { it == null }

    /** 225 characters: '.' for an empty square, a lowercase letter for a blank. */
    fun encode(): String = cells.joinToString("") { tile ->
        when {
            tile == null -> "."
            tile.blank -> tile.letter.lowercase()
            else -> tile.letter.toString()
        }
    }

    override fun equals(other: Any?) = other is Board && other.cells == cells
    override fun hashCode() = cells.hashCode()
    override fun toString() = encode().chunked(SIZE).joinToString("\n")

    companion object {
        const val SIZE = 15
        val CENTER = Cell(7, 7)
        val EMPTY = Board(List(SIZE * SIZE) { null })

        /** Reads [encode]'s format; null if it isn't a valid board. */
        fun decode(text: String): Board? {
            if (text.length != SIZE * SIZE) return null
            return Board(text.map { char ->
                when {
                    char == '.' -> null
                    Letters.isLetter(char) -> Tile(char)
                    Letters.isLetter(char.uppercaseChar()) -> Tile(char.uppercaseChar(), blank = true)
                    else -> return null
                }
            })
        }
    }
}
