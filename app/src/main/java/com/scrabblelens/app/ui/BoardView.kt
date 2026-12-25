package com.scrabblelens.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.scrabblelens.app.R
import com.scrabblelens.app.game.Board
import com.scrabblelens.app.game.Cell
import com.scrabblelens.app.game.LetterValues
import com.scrabblelens.app.game.Premium

/**
 * The board with row and column labels. [highlighted] squares are the new tiles, [doubtful] ones
 * need a look; [unnamedBlanks] hold a blank whose letter isn't chosen yet.
 */
@Composable
fun BoardView(
    board: Board,
    values: LetterValues,
    modifier: Modifier = Modifier,
    highlighted: Set<Cell> = emptySet(),
    doubtful: Set<Cell> = emptySet(),
    unnamedBlanks: Set<Cell> = emptySet(),
    labelColor: Color = Color.Gray,
    onTap: ((Cell) -> Unit)? = null,
) {
    val measurer = rememberTextMeasurer(cacheSize = 128)
    val density = LocalDensity.current
    val description = stringResource(R.string.board_description)
    val currentOnTap by rememberUpdatedState(onTap)
    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                detectTapGestures { at ->
                    val unit = size.width / UNITS
                    val col = ((at.x / unit) - LABEL).toInt()
                    val row = ((at.y / unit) - LABEL).toInt()
                    if (at.x > LABEL * unit && at.y > LABEL * unit && row < Board.SIZE && col < Board.SIZE) {
                        currentOnTap?.invoke(Cell(row, col))
                    }
                }
            }
    ) {
        val unit = size.width / UNITS
        fun style(scale: Float, color: Color, weight: FontWeight) =
            TextStyle(color = color, fontSize = with(density) { (unit * scale).toSp() }, fontWeight = weight)

        for (i in 0 until Board.SIZE) {
            val middle = (LABEL + i + 0.5f) * unit
            val label = style(0.42f, labelColor, FontWeight.Medium)
            centered(measurer, "${i + 1}", label, Offset(middle, LABEL * unit / 2))
            centered(measurer, "${'A' + i}", label, Offset(LABEL * unit / 2, middle))
        }
        drawRect(BoardColors.line, Offset(LABEL * unit, LABEL * unit), Size(unit * 15, unit * 15))
        val gap = unit * 0.04f
        for (row in 0 until Board.SIZE) for (col in 0 until Board.SIZE) {
            val cell = Cell(row, col)
            val topLeft = Offset((LABEL + col) * unit, (LABEL + row) * unit)
            val center = topLeft + Offset(unit / 2, unit / 2)
            val tile = board[cell]
            val premium = Premium.at(row, col)
            drawRect(premium.color(), topLeft + Offset(gap, gap), Size(unit - 2 * gap, unit - 2 * gap))
            if (tile == null && cell !in unnamedBlanks) {
                val text = if (cell == Board.CENTER) "★" else premium.label()
                if (text.isNotEmpty()) {
                    centered(measurer, text, style(0.36f, Color.White.copy(alpha = 0.9f), FontWeight.SemiBold), center)
                }
                continue
            }
            val face = when (cell) {
                in doubtful, in unnamedBlanks -> BoardColors.doubt
                in highlighted -> BoardColors.newTile
                else -> BoardColors.tile
            }
            drawRoundRect(
                face, topLeft + Offset(gap, gap), Size(unit - 2 * gap, unit - 2 * gap), CornerRadius(unit * 0.12f),
            )
            val ink = if (tile == null || tile.blank) BoardColors.blankInk else BoardColors.ink
            centered(
                measurer, tile?.letter?.toString() ?: "?", style(0.58f, ink, FontWeight.Bold),
                center - Offset(unit * 0.05f, unit * 0.04f),
            )
            if (tile != null && !tile.blank) {
                centered(
                    measurer, "${values.points(tile)}", style(0.26f, ink, FontWeight.SemiBold),
                    topLeft + Offset(unit * 0.82f, unit * 0.8f),
                )
            }
        }
    }
}

/** Width of the label strip, in squares. */
private const val LABEL = 0.7f
private const val UNITS = Board.SIZE + LABEL

private fun DrawScope.centered(measurer: TextMeasurer, text: String, style: TextStyle, center: Offset) {
    val layout = measurer.measure(text, style, softWrap = false)
    drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

private fun Premium.color(): Color = when (this) {
    Premium.None -> BoardColors.square
    Premium.DoubleLetter -> BoardColors.doubleLetter
    Premium.TripleLetter -> BoardColors.tripleLetter
    Premium.DoubleWord -> BoardColors.doubleWord
    Premium.TripleWord -> BoardColors.tripleWord
}

/** L = letter (litera), S = word (słowo). */
private fun Premium.label(): String = when (this) {
    Premium.None -> ""
    Premium.DoubleLetter -> "2L"
    Premium.TripleLetter -> "3L"
    Premium.DoubleWord -> "2S"
    Premium.TripleWord -> "3S"
}
