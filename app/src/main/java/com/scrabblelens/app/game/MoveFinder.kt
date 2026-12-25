package com.scrabblelens.app.game

/** A legal move: [word] starts at [start]; [placed] are the tiles from the rack. */
data class Suggestion(
    val word: String,
    val start: Cell,
    val across: Boolean,
    val placed: Map<Cell, Tile>,
    val points: Int,
)

/** Letters on a player's rack; a blank is [BLANK]. */
object Rack {
    const val BLANK = '?'
}

/**
 * Finds the best-scoring moves by walking the word graph from every possible starting square, in
 * both directions, with the letters of the rack and those already on the board.
 */
class MoveFinder(private val lexicon: Lexicon) {
    /**
     * The [limit] best moves, best first. [rack] holds up to 7 letters, [Rack.BLANK] for a blank.
     * [isCancelled] is asked now and then; when true, the search stops early.
     */
    fun find(
        board: Board,
        rack: List<Char>,
        values: LetterValues = LetterValues.DEFAULT,
        limit: Int = 30,
        isCancelled: () -> Boolean = { false },
    ): List<Suggestion> {
        require(rack.size <= MoveAnalyzer.RACK_SIZE)
        val best = Best(limit)
        for (across in listOf(true, false)) Search(board, rack, values, across, best, isCancelled).run()
        return best.result()
    }

    /** Keeps the best moves; the same word in the same place counts once. */
    private class Best(private val limit: Int) {
        private val moves = ArrayList<Suggestion>()

        fun wants(points: Int) = moves.size < limit || points > moves.last().points

        fun add(move: Suggestion) {
            val same = moves.indexOfFirst {
                it.word == move.word && it.start == move.start && it.across == move.across ||
                    // One tile can make a word in both directions
                    move.placed.size == 1 && it.placed.keys == move.placed.keys &&
                    it.placed.values.single().letter == move.placed.values.single().letter
            }
            if (same >= 0) {
                if (moves[same].points >= move.points) return
                moves.removeAt(same)
            }
            val at = moves.indexOfFirst { it.points < move.points }
            moves.add(if (at < 0) moves.size else at, move)
            if (moves.size > limit) moves.removeAt(moves.size - 1)
        }

        fun result(): List<Suggestion> = moves.toList()
    }

    /** All moves in one direction; for words going down, rows and columns are swapped. */
    private inner class Search(
        board: Board,
        rack: List<Char>,
        values: LetterValues,
        private val across: Boolean,
        private val best: Best,
        private val isCancelled: () -> Boolean,
    ) {
        private val points = IntArray(LETTERS) { values.points(Letters.ALPHABET[it]) }
        private val tiles = Array(N * N) { i -> board[cell(i / N, i % N)] }
        /** Letter on each square, -1 if empty. */
        private val letters = IntArray(N * N) { i -> tiles[i]?.let { Letters.ALPHABET.indexOf(it.letter) } ?: -1 }
        private val worth = IntArray(N * N) { i -> tiles[i]?.let(values::points) ?: 0 }
        private val premiums = Array(N * N) { Premium.at(it / N, it % N) }

        /** Letters (as bits) that fit the crossing word on each empty square. */
        private val fits = IntArray(N * N) { -1 }
        /** Points of the tiles in the crossing word; -1 if nothing crosses. */
        private val crossing = IntArray(N * N) { -1 }
        /** Empty squares that connect a move to the board. */
        private val anchors = BooleanArray(N * N)

        private val left = IntArray(LETTERS)
        private var blanks = 0
        private var total = 0

        // The move being tried: letter per column, and whether it is a blank from the rack
        private val tried = IntArray(N)
        private val asBlank = BooleanArray(N)
        private var row = 0
        private var start = 0

        init {
            for (letter in rack) {
                if (letter == Rack.BLANK) blanks++ else left[Letters.ALPHABET.indexOf(letter)]++
                total++
            }
            if (board.isEmpty) anchors[N / 2 * N + N / 2] = true
            for (r in 0 until N) for (c in 0 until N) {
                val i = r * N + c
                if (letters[i] >= 0) continue
                val above = r > 0 && letters[i - N] >= 0
                val below = r < N - 1 && letters[i + N] >= 0
                val beside = c > 0 && letters[i - 1] >= 0 || c < N - 1 && letters[i + 1] >= 0
                if (above || below || beside) anchors[i] = true
                if (above || below) cross(r, c)
            }
        }

        private fun cell(r: Int, c: Int) = if (across) Cell(r, c) else Cell(c, r)

        private fun cross(r: Int, c: Int) {
            var first = r
            while (first > 0 && letters[(first - 1) * N + c] >= 0) first--
            var sum = 0
            var node = lexicon.root
            for (k in first until r) {
                sum += worth[k * N + c]
                val edge = if (node == 0) -1 else lexicon.find(node, letters[k * N + c])
                node = if (edge < 0) 0 else Lexicon.next(edge)
            }
            var last = r
            while (last < N - 1 && letters[(last + 1) * N + c] >= 0) {
                last++
                sum += worth[last * N + c]
            }
            var mask = 0
            for (letter in 0 until LETTERS) {
                var edge = lexicon.find(node, letter)
                for (k in r + 1..last) {
                    if (edge < 0) break
                    edge = lexicon.find(Lexicon.next(edge), letters[k * N + c])
                }
                if (edge >= 0 && Lexicon.endsWord(edge)) mask = mask or (1 shl letter)
            }
            fits[r * N + c] = mask
            crossing[r * N + c] = sum
        }

        fun run() {
            for (r in 0 until N) for (c in 0 until N) {
                if (isCancelled()) return
                // A word starts after an empty square and must reach an anchor with the rack
                if (c > 0 && letters[r * N + c - 1] >= 0) continue
                var needed = 0
                val reachable = (c until N).any { k ->
                    val i = r * N + k
                    if (letters[i] < 0) needed++
                    needed <= total && anchors[i]
                }
                if (!reachable) continue
                row = r
                start = c
                step(c, lexicon.root, placed = 0, touches = false, sum = 0, factor = 1, crossed = 0)
            }
        }

        private fun step(c: Int, node: Int, placed: Int, touches: Boolean, sum: Int, factor: Int, crossed: Int) {
            if (c == N || node == 0) return
            val i = row * N + c
            if (letters[i] >= 0) {
                val edge = lexicon.find(node, letters[i])
                if (edge < 0) return
                tried[c] = letters[i]
                finish(c, edge, placed, touches, sum + worth[i], factor, crossed)
                return
            }
            if (placed == total) return
            var e = node
            while (true) {
                val edge = lexicon.edge(e++)
                val letter = Lexicon.letterOf(edge)
                if (fits[i] and (1 shl letter) != 0) {
                    if (left[letter] > 0) {
                        left[letter]--
                        place(c, i, edge, letter, points[letter], placed, touches, sum, factor, crossed)
                        left[letter]++
                    }
                    if (blanks > 0) {
                        blanks--
                        asBlank[c] = true
                        place(c, i, edge, letter, 0, placed, touches, sum, factor, crossed)
                        asBlank[c] = false
                        blanks++
                    }
                }
                if (Lexicon.isLast(edge)) return
            }
        }

        private fun place(
            c: Int, i: Int, edge: Int, letter: Int, value: Int,
            placed: Int, touches: Boolean, sum: Int, factor: Int, crossed: Int,
        ) {
            tried[c] = letter
            val premium = premiums[i]
            val worth = value * premium.letterFactor
            val cross = if (crossing[i] >= 0) (crossing[i] + worth) * premium.wordFactor else 0
            finish(c, edge, placed + 1, touches || anchors[i], sum + worth, factor * premium.wordFactor, crossed + cross)
        }

        /** The word up to column [c] exists as a beginning: record it if complete, then go on. */
        private fun finish(c: Int, edge: Int, placed: Int, touches: Boolean, sum: Int, factor: Int, crossed: Int) {
            val ends = c == N - 1 || letters[row * N + c + 1] < 0
            if (ends && touches && placed > 0 && Lexicon.endsWord(edge)) {
                val score = sum * factor + crossed + if (placed == MoveAnalyzer.RACK_SIZE) MoveAnalyzer.BINGO_BONUS else 0
                if (best.wants(score)) record(c, score)
            }
            step(c + 1, Lexicon.next(edge), placed, touches, sum, factor, crossed)
        }

        private fun record(end: Int, score: Int) {
            best.add(Suggestion(
                word = (start..end).joinToString("") { Letters.ALPHABET[tried[it]].toString() },
                start = cell(row, start),
                across = across,
                placed = (start..end).filter { letters[row * N + it] < 0 }
                    .associate { cell(row, it) to Tile(Letters.ALPHABET[tried[it]], asBlank[it]) },
                points = score,
            ))
        }
    }

    private companion object {
        const val N = Board.SIZE
        val LETTERS = Letters.ALPHABET.length
    }
}
