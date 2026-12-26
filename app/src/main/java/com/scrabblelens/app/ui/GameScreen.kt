package com.scrabblelens.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.scrabblelens.app.R
import com.scrabblelens.app.data.Game
import com.scrabblelens.app.game.LetterValues

@Composable
fun GameScreen(
    game: Game,
    values: LetterValues,
    scans: Int,
    problem: ScanProblem?,
    counted: CountedMove?,
    onCheck: () -> Unit,
    onDiscard: () -> Unit,
    onTakeBack: () -> Unit,
    newVersion: String?,
    onScan: () -> Unit,
    onLive: () -> Unit,
    onEnterByHand: () -> Unit,
    onSuggest: () -> Unit,
    onPass: () -> Unit,
    onUndo: () -> Unit,
    onNewGame: () -> Unit,
    onSettings: () -> Unit,
) {
    var askNewGame by rememberSaveable { mutableStateOf(false) }
    if (askNewGame) {
        AlertDialog(
            onDismissRequest = { askNewGame = false },
            text = { Text(stringResource(R.string.new_game_question)) },
            confirmButton = {
                TextButton(onClick = { askNewGame = false; onNewGame() }) { Text(stringResource(R.string.new_game)) }
            },
            dismissButton = {
                TextButton(onClick = { askNewGame = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    Scaffold(topBar = {
        TopBar(stringResource(R.string.now_playing, game.players[game.currentPlayer])) {
            IconButton(onClick = { askNewGame = true }) {
                Icon(Icons.Default.RestartAlt, stringResource(R.string.new_game))
            }
            IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, stringResource(R.string.settings)) }
        }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (newVersion != null) {
                Card(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.update_banner, newVersion), Modifier.padding(12.dp))
                }
            }
            when {
                problem != null -> ProblemCard(problem, scans, onCheck, onDiscard)
                scans > 0 -> ReadingCard(scans)
            }
            if (counted != null) CountedCard(counted, onTakeBack)
            Scores(game)
            BoardView(
                board = game.board,
                values = values,
                highlighted = game.board.tiles.keys - game.boardBefore.tiles.keys,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onScan, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null)
                Text(stringResource(R.string.scan_move), Modifier.padding(start = 8.dp))
            }
            OutlinedButton(onClick = onLive, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Videocam, contentDescription = null)
                Text(stringResource(R.string.live_mode), Modifier.padding(start = 8.dp))
            }
            // The next turn can't begin before the photos are settled
            val settled = scans == 0
            OutlinedButton(onClick = onSuggest, enabled = settled, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Lightbulb, contentDescription = null)
                Text(stringResource(R.string.suggest_word), Modifier.padding(start = 8.dp))
            }
            OutlinedButton(onClick = onEnterByHand, enabled = settled, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.enter_by_hand))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPass, enabled = settled, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.pass_turn))
                }
                OutlinedButton(
                    onClick = onUndo, enabled = settled && game.turns.isNotEmpty(), modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.undo))
                }
            }
            ScoreTable(game)
        }
    }
}

/** The first photo waits for the user. */
@Composable
fun ProblemCard(problem: ScanProblem, scans: Int, onCheck: () -> Unit, onDiscard: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.check_move), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(when (problem) {
                is ScanProblem.Check -> R.string.check_move_doubt
                ScanProblem.BoardNotFound -> R.string.check_move_corners
                ScanProblem.Unreadable -> R.string.photo_failed
            }))
            if (scans > 1) Text(stringResource(R.string.photos_waiting, scans - 1))
            Row(Modifier.align(Alignment.End)) {
                val colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer)
                TextButton(onClick = onDiscard, colors = colors) { Text(stringResource(R.string.discard_photo)) }
                TextButton(onClick = onCheck, colors = colors) {
                    Text(stringResource(if (problem == ScanProblem.Unreadable) R.string.scan_again else R.string.check))
                }
            }
        }
    }
}

@Composable
private fun ReadingCard(scans: Int) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Column {
                Text(stringResource(R.string.reading_board))
                if (scans > 1) Text(stringResource(R.string.photos_waiting, scans - 1))
            }
        }
    }
}

/** What was counted without asking. */
@Composable
fun CountedCard(counted: CountedMove, onTakeBack: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    R.string.counted, counted.player,
                    counted.move.words.joinToString(", ") { it.text }, counted.move.points,
                ),
                Modifier.weight(1f).padding(vertical = 12.dp),
            )
            TextButton(
                onClick = onTakeBack,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
            ) { Text(stringResource(R.string.undo)) }
        }
    }
}

@Composable
private fun Scores(game: Game) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        game.players.forEachIndexed { i, name ->
            val current = i == game.currentPlayer
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(
                    containerColor = if (current) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (current) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                    Text("${game.score(i)}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** The score sheet: a column per player, a row per round, and the sums. */
@Composable
private fun ScoreTable(game: Game) {
    val started = game.startScores.any { it != 0 }
    if (game.turns.isEmpty() && !started) return
    Text(stringResource(R.string.history), style = MaterialTheme.typography.titleMedium)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 8.dp)) {
            TableRow("", game.players.size) { player ->
                Text(
                    game.players[player], maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (started) {
                HorizontalDivider()
                TableRow("", game.players.size) { player ->
                    Text("${game.startScores[player]}", fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.points_before), style = MaterialTheme.typography.bodySmall)
                }
            }
            game.rounds().forEachIndexed { i, round ->
                HorizontalDivider()
                TableRow("${i + 1}", game.players.size) { player ->
                    val turn = round[player] ?: return@TableRow
                    Text("${turn.points}", fontWeight = FontWeight.Bold)
                    Text(
                        if (turn.words.isEmpty()) stringResource(R.string.passed) else turn.words.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    )
                }
            }
            HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TableRow("Σ", game.players.size) { player ->
                Text(
                    "${game.score(player)}",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun TableRow(label: String, players: Int, cell: @Composable ColumnScope.(Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, Modifier.width(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
        for (player in 0 until players) {
            Column(
                Modifier.weight(1f).padding(horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { cell(player) }
        }
    }
}
