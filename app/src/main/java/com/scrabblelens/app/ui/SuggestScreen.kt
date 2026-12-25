package com.scrabblelens.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.scrabblelens.app.R
import com.scrabblelens.app.game.Board
import com.scrabblelens.app.game.LetterValues
import com.scrabblelens.app.game.Letters
import com.scrabblelens.app.game.MoveAnalyzer
import com.scrabblelens.app.game.Rack
import com.scrabblelens.app.game.Suggestion

/** The player enters the rack and gets the best moves for the current board. */
@Composable
fun SuggestScreen(
    board: Board,
    values: LetterValues,
    rack: List<Char>,
    state: Screen.Suggest,
    onRack: (List<Char>) -> Unit,
    onFind: () -> Unit,
    onSelect: (Int) -> Unit,
    onPlay: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(topBar = { TopBar(stringResource(R.string.suggest_title), onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val results = state.results
            if (results == null) {
                RackEditor(rack, state.busy, onRack, onFind)
            } else {
                Results(board, values, results, state.selected, onSelect, onPlay)
                OutlinedButton(onClick = { onRack(rack) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.change_letters))
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.RackEditor(rack: List<Char>, busy: Boolean, onRack: (List<Char>) -> Unit, onFind: () -> Unit) {
    Text(stringResource(R.string.rack_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until MoveAnalyzer.RACK_SIZE) {
            val slot = Modifier.weight(1f).aspectRatio(1f)
            val letter = rack.getOrNull(i)
            if (letter == null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = slot,
                ) {}
            } else {
                TileButton(label(letter), slot) { onRack(rack.filterIndexed { k, _ -> k != i }) }
            }
        }
    }
    val full = rack.size == MoveAnalyzer.RACK_SIZE
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (letter in Letters.ALPHABET) {
            TileButton(letter.toString(), Modifier.size(48.dp), enabled = !full) { onRack(rack + letter) }
        }
        TileButton(
            stringResource(R.string.blank_key), Modifier.height(48.dp).widthIn(min = 96.dp), enabled = !full,
        ) { onRack(rack + Rack.BLANK) }
    }
    Button(onClick = onFind, enabled = rack.isNotEmpty() && !busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(if (busy) R.string.searching else R.string.find_words))
    }
    TextButton(
        onClick = { onRack(emptyList()) }, enabled = rack.isNotEmpty(),
        modifier = Modifier.align(Alignment.CenterHorizontally),
    ) { Text(stringResource(R.string.clear)) }
}

private fun label(letter: Char) = if (letter == Rack.BLANK) "?" else letter.toString()

@Composable
private fun TileButton(text: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(6.dp),
        color = if (enabled) BoardColors.tile else BoardColors.tile.copy(alpha = 0.5f),
        contentColor = BoardColors.ink,
        modifier = modifier,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Results(
    board: Board,
    values: LetterValues,
    results: List<Suggestion>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onPlay: () -> Unit,
) {
    val move = results.getOrNull(selected)
    BoardView(
        board = move?.placed?.entries?.fold(board) { b, (cell, tile) -> b.with(cell, tile) } ?: board,
        values = values,
        highlighted = move?.placed?.keys.orEmpty(),
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (move == null) {
        Text(stringResource(R.string.no_words))
        return
    }
    Button(onClick = onPlay, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.play_word, move.word, move.points))
    }
    results.forEachIndexed { i, suggestion ->
        Surface(
            selected = i == selected,
            onClick = { onSelect(i) },
            shape = RoundedCornerShape(8.dp),
            color = if (i == selected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(suggestion.word, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(
                            if (suggestion.across) R.string.suggestion_across else R.string.suggestion_down,
                            suggestion.start.name,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("${suggestion.points}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}
