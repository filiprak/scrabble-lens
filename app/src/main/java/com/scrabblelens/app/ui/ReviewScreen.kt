package com.scrabblelens.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.scrabblelens.app.R
import com.scrabblelens.app.game.Cell
import com.scrabblelens.app.game.Letters
import com.scrabblelens.app.game.MoveProblem
import com.scrabblelens.app.game.MoveResult
import com.scrabblelens.app.game.Tile
import com.scrabblelens.app.scan.Review

@Composable
fun ReviewScreen(
    review: Review,
    hasPhoto: Boolean,
    onSetTile: (Cell, Tile?) -> Unit,
    onConfirm: () -> Unit,
    onScanAgain: () -> Unit,
    onFixGrid: () -> Unit,
    onBack: () -> Unit,
) {
    var editing by remember { mutableStateOf<Cell?>(null) }
    editing?.let { cell ->
        LetterDialog(
            cell = cell,
            current = review.next[cell],
            startBlank = review.next[cell]?.blank ?: (cell in review.blanks),
            canRemove = review.next[cell] != null || cell in review.blanks,
            onPick = { onSetTile(cell, it); editing = null },
            onDismiss = { editing = null },
        )
    }
    val move = review.move
    Scaffold(
        topBar = { TopBar(stringResource(if (review.baseline) R.string.join_review_title else R.string.review_title), onBack) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BoardView(
                board = review.next,
                values = review.values,
                highlighted = if (review.baseline) emptySet() else review.newTiles,
                doubtful = review.uncertain,
                unnamedBlanks = review.blanks,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                onTap = { if (review.previous[it] == null) editing = it },
            )
            Text(
                stringResource(if (review.baseline) R.string.join_review_hint else R.string.review_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (review.blanks.isNotEmpty()) Notice(stringResource(R.string.blanks_pending, review.blanks.names()))
            if (review.uncertain.isNotEmpty()) Notice(stringResource(R.string.uncertain, review.uncertain.names()))
            if (review.different.isNotEmpty()) Notice(stringResource(R.string.different, review.different.names()))
            if (review.missing.isNotEmpty()) Notice(stringResource(R.string.missing, review.missing.names()))

            if (!review.baseline && review.blanks.isEmpty() && review.unknownWords.isNotEmpty()) {
                Notice(stringResource(R.string.unknown_words, review.unknownWords.joinToString(", ")))
            }

            if (review.baseline) {
                if (review.next.isEmpty && review.blanks.isEmpty()) Notice(stringResource(R.string.join_no_tiles))
            } else when (move) {
                is MoveResult.Play -> if (review.blanks.isEmpty()) Points(move)
                is MoveResult.Invalid -> if (review.blanks.isEmpty()) Notice(problemText(move))
                MoveResult.NoNewTiles -> if (review.blanks.isEmpty()) Notice(stringResource(R.string.problem_none))
            }
            Button(onClick = onConfirm, enabled = review.canConfirm, modifier = Modifier.fillMaxWidth()) {
                if (review.baseline) {
                    Text(stringResource(R.string.join_confirm))
                } else {
                    val points = if (review.canConfirm) (move as MoveResult.Play).points else 0
                    Text(stringResource(R.string.confirm_points, points))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onScanAgain, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.scan_again))
                }
                if (hasPhoto) {
                    OutlinedButton(onClick = onFixGrid, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.fix_grid))
                    }
                }
            }
        }
    }
}

private fun Set<Cell>.names() = sortedWith(compareBy({ it.row }, { it.col })).joinToString(", ") { it.name }

@Composable
private fun problemText(move: MoveResult.Invalid): String = when (move.problem) {
    MoveProblem.BoardChanged -> stringResource(R.string.problem_changed, move.cells.names())
    MoveProblem.TooManyTiles -> stringResource(R.string.problem_too_many)
    MoveProblem.NotInLine -> stringResource(R.string.problem_line, move.cells.names())
    MoveProblem.Gap -> stringResource(R.string.problem_gap)
    MoveProblem.MissesCenter -> stringResource(R.string.problem_center)
    MoveProblem.TooShort -> stringResource(R.string.problem_short)
    MoveProblem.NotConnected -> stringResource(R.string.problem_connect)
}

@Composable
private fun Notice(text: String) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) { Text(text, Modifier.padding(12.dp)) }
}

@Composable
private fun Points(move: MoveResult.Play) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (word in move.words) Line(word.text, "${word.points}")
            if (move.bonus > 0) Line(stringResource(R.string.bingo), "+${move.bonus}")
            Text(
                stringResource(R.string.total_points, move.points),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LetterDialog(
    cell: Cell,
    current: Tile?,
    startBlank: Boolean,
    canRemove: Boolean,
    onPick: (Tile?) -> Unit,
    onDismiss: () -> Unit,
) {
    var blank by remember(cell) { mutableStateOf(startBlank) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.square, cell.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth().toggleable(blank, role = Role.Checkbox) { blank = it }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(checked = blank, onCheckedChange = null)
                    Text(stringResource(R.string.blank_tile))
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (letter in Letters.ALPHABET) {
                        Surface(
                            onClick = { onPick(Tile(letter, blank)) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (letter == current?.letter) BoardColors.newTile else BoardColors.tile,
                            contentColor = if (blank) BoardColors.blankInk else BoardColors.ink,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) { Text(letter.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        dismissButton = if (canRemove) {
            { TextButton(onClick = { onPick(null) }) { Text(stringResource(R.string.remove_tile)) } }
        } else null,
    )
}
