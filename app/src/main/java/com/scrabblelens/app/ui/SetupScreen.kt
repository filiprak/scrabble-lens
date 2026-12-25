package com.scrabblelens.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.scrabblelens.app.R

private const val MAX_PLAYERS = 4

@Composable
fun SetupScreen(onStart: (List<String>) -> Unit, onSettings: () -> Unit) {
    var names by rememberSaveable { mutableStateOf(listOf("", "")) }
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
            names.forEachIndexed { i, name ->
                OutlinedTextField(
                    value = name,
                    onValueChange = { value -> names = names.mapIndexed { k, n -> if (k == i) value else n } },
                    label = { Text(stringResource(R.string.player_n, i + 1)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    trailingIcon = if (names.size > 1) {
                        {
                            IconButton(onClick = { names = names.filterIndexed { k, _ -> k != i } }) {
                                Icon(Icons.Default.Close, stringResource(R.string.remove_player))
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (names.size < MAX_PLAYERS) {
                TextButton(onClick = { names = names + "" }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text(stringResource(R.string.add_player), Modifier.padding(start = 8.dp))
                }
            }
            Button(
                onClick = {
                    onStart(names.mapIndexed { i, n -> n.trim().ifEmpty { resources.getString(R.string.player_n, i + 1) } })
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.start_game)) }
        }
    }
}
