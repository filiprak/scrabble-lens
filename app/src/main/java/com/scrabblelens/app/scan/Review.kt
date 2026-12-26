package com.scrabblelens.app.scan

import com.scrabblelens.app.game.Board
import com.scrabblelens.app.game.Cell
import com.scrabblelens.app.game.LetterValues
import com.scrabblelens.app.game.Lexicon
import com.scrabblelens.app.game.MoveAnalyzer
import com.scrabblelens.app.game.MoveResult
import com.scrabblelens.app.game.Tile
import com.scrabblelens.app.vision.BoardComparison

/** A move before it counts, with everything about it that may need the user's eye. */
data class Review(
    val previous: Board,
    val next: Board,
    val values: LetterValues,
    val lexicon: Lexicon,
    /** Tiles read with low confidence and not yet checked by the user. */
    val uncertain: Set<Cell> = emptySet(),
    /** Blanks whose letter the user still has to choose. */
    val blanks: Set<Cell> = emptySet(),
    val missing: Set<Cell> = emptySet(),
    val different: Set<Cell> = emptySet(),
    /** The starting position of a game joined in the middle: nothing is scored. */
    val baseline: Boolean = false,
) {
    val move: MoveResult = MoveAnalyzer.analyze(previous, next, values)

    /** Words of the move that the dictionary doesn't have; they may still be confirmed. */
    val unknownWords: List<String> =
        (move as? MoveResult.Play)?.words.orEmpty().map { it.text }.filter { it !in lexicon }

    val newTiles: Set<Cell> get() = next.tiles.keys - previous.tiles.keys

    val canConfirm: Boolean
        get() = blanks.isEmpty() && if (baseline) !next.isEmpty else move is MoveResult.Play

    /** Nothing is in doubt, so the move may count without the user confirming it. */
    val isCertain: Boolean
        get() = !baseline && canConfirm && unknownWords.isEmpty() &&
            uncertain.isEmpty() && missing.isEmpty() && different.isEmpty()

    /** Corrects one new square; null removes the tile. Confirmed tiles stay as they are. */
    fun withTile(cell: Cell, tile: Tile?): Review =
        if (previous[cell] != null) this
        else copy(next = next.with(cell, tile), uncertain = uncertain - cell, blanks = blanks - cell)

    companion object {
        /**
         * Letters read with less confidence are shown as uncertain. In a test with 8000 difficult
         * synthetic tiles, 99.5 % were above this and one of those was wrong.
         */
        const val SURE = 0.9

        fun of(
            previous: Board,
            comparison: BoardComparison,
            values: LetterValues,
            lexicon: Lexicon,
            baseline: Boolean = false,
        ) = Review(
            previous = previous,
            next = comparison.next,
            values = values,
            lexicon = lexicon,
            uncertain = comparison.added.filterValues { it.letter != null && it.confidence < SURE }.keys,
            blanks = comparison.blanks,
            missing = comparison.missing,
            different = comparison.different.keys,
            baseline = baseline,
        )
    }
}
