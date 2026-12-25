package com.scrabblelens.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.scrabblelens.app.R
import com.scrabblelens.app.data.Game

private const val MAX_PLAYERS = 4

@Composable
fun SetupScreen(
    /** The game being joined, to keep what was entered after coming back from the camera. */
    joining: Game?,
    onStart: (List<String>) -> Unit,
    onJoin: (Game) -> Unit,
    onSettings: () -> Unit,
) {
    var names by rememberSaveable { mutableStateOf(joining?.players ?: listOf("", "")) }
    var inProgress by rememberSaveable { mutableStateOf(joining != null) }
    var points by rememberSaveable { mutableStateOf(joining?.startScores?.map { "$it" } ?: listOf("", "")) }
    var next by rememberSaveable { mutableIntStateOf(joining?.firstPlayer ?: 0) }
    val resources = LocalResources.current
    Scaffold(topBar = {
        TopBar(stringResource(R.string.setup_title)) {
            IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, stringResource(R.string.settings)) }
        }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.setup_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().toggleable(inProgress, role = Role.Switch) { inProgress = it },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.join_game), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.join_game_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = inProgress, onCheckedChange = null)
            }
            names.forEachIndexed { i, name ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { value -> names = names.mapIndexed { k, n -> if (k == i) value else n } },
                        label = { Text(stringResource(R.string.player_n, i + 1)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        trailingIcon = if (names.size > 1) {
                            {
                                IconButton(onClick = { 
                                    names = names.filterIndexed { k, _ -> k != i }
                                    points = points.filterIndexed { k, _ -> k != i }
                                    next = (if (next > i) next - 1 else next).coerceAtMost(names.size - 1)
                                }) {
                                    Icon(Icons.Default.Close, stringResource(R.string.remove_player))
                                }
                            }
                        } else null,
                        modifier = Modifier.weight(1f),
                    )
                    if (inProgress) {
                        OutlinedTextField(
                            value = points[i],
                            onValueChange = { value ->
                                val digits = value.filter { it in '0'..'9' }.take(4)
                                points = points.mapIndexed { k, p -> if (k == i) digits else p }
                            },
                            label = { Text(stringResource(R.string.points_label)) },
                            placeholder = { Text("0") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(104.dp),
                        )
                    }
                }
            }
            if (names.size < MAX_PLAYERS) {
                TextButton(onClick = { names = names + ""; points = points + "" }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text(stringResource(R.string.add_player), Modifier.padding(start = 8.dp))
                }
            }
            val players = names.mapIndexed { i, n -> n.trim().ifEmpty { resources.getString(R.string.player_n, i + 1) } }
            if (inProgress) {
                Text(stringResource(R.string.who_is_next), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    players.forEachIndexed { i, name ->
                        FilterChip(selected = i == next, onClick = { next = i }, label = { Text(name) })
                    }
                }
            }
            Button(
                onClick = {
                    if (inProgress) {
                        onJoin(Game(players, startScores = points.map { it.toIntOrNull() ?: 0 }, firstPlayer = next))
                    } else {
                        onStart(players)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(if (inProgress) R.string.join_scan else R.string.start_game)) }
        }
    }
}
