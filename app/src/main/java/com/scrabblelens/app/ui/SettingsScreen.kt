package com.scrabblelens.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.scrabblelens.app.BuildConfig
import com.scrabblelens.app.R
import com.scrabblelens.app.game.LetterValues
import com.scrabblelens.app.game.Letters

@Composable
fun SettingsScreen(
    state: UpdateUiState,
    values: LetterValues,
    onValues: (LetterValues) -> Unit,
    autoCount: Boolean,
    onAutoCount: (Boolean) -> Unit,
    onBack: () -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
) {
    Scaffold(topBar = { TopBar(stringResource(R.string.settings), onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.scanning), style = MaterialTheme.typography.titleLarge)
            Row(
                Modifier.fillMaxWidth().toggleable(autoCount, role = Role.Switch, onValueChange = onAutoCount),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.auto_count))
                    Text(
                        stringResource(R.string.auto_count_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = autoCount, onCheckedChange = null)
            }

            LetterValuesSection(values, onValues)

            Text(
                stringResource(R.string.updates),
                Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME))
            if (state.supported) {
                Update(state, onCheck, onDownload, onInstall)
            } else {
                Text(stringResource(R.string.debug_build), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Text(
                stringResource(R.string.dictionary),
                Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(R.string.dictionary_credit), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.hand_credit), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LetterValuesSection(values: LetterValues, onValues: (LetterValues) -> Unit) {
    var editing by rememberSaveable { mutableStateOf<Char?>(null) }
    editing?.let { letter ->
        ValueDialog(
            letter = letter,
            current = values.points(letter),
            onSave = { onValues(values.with(letter, it)); editing = null },
            onDismiss = { editing = null },
        )
    }
    Text(
        stringResource(R.string.letter_values),
        Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleLarge,
    )
    Text(stringResource(R.string.letter_values_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (letter in Letters.ALPHABET) {
            Surface(
                onClick = { editing = letter },
                shape = RoundedCornerShape(6.dp),
                color = if (values.isChanged(letter)) BoardColors.newTile else BoardColors.tile,
                contentColor = BoardColors.ink,
                modifier = Modifier.size(48.dp),
            ) {
                Box(Modifier.padding(horizontal = 5.dp, vertical = 2.dp)) {
                    Text(
                        letter.toString(), Modifier.align(Alignment.TopStart),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "${values.points(letter)}", Modifier.align(Alignment.BottomEnd),
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
    OutlinedButton(onClick = { onValues(LetterValues.DEFAULT) }, enabled = !values.isDefault) {
        Text(stringResource(R.string.restore_defaults))
    }
}

@Composable
private fun ValueDialog(letter: Char, current: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable(letter) { mutableStateOf("$current") }
    val value = text.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.value_of, letter.toString())) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { input -> text = input.filter { it in '0'..'9' }.take(2) },
                label = { Text(stringResource(R.string.points_label)) },
                supportingText = { Text(stringResource(R.string.default_value, Letters.points(letter))) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = {
            TextButton(onClick = { value?.let(onSave) }, enabled = value != null) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Update(state: UpdateUiState, onCheck: () -> Unit, onDownload: () -> Unit, onInstall: () -> Unit) {
    val check = @Composable { Button(onClick = onCheck) { Text(stringResource(R.string.check_updates)) } }
    when (val status = state.status) {
        UpdateStatus.Idle -> check()
        UpdateStatus.Checking -> Text(stringResource(R.string.checking))
        UpdateStatus.UpToDate -> { Text(stringResource(R.string.up_to_date)); check() }
        UpdateStatus.NoBuild -> { Text(stringResource(R.string.no_build)); check() }
        is UpdateStatus.Failed -> { Text(stringResource(R.string.update_failed, status.message)); check() }
        is UpdateStatus.Available -> Button(onClick = onDownload) {
            Text(stringResource(R.string.download_update, status.update.versionName))
        }
        is UpdateStatus.Downloading -> {
            Text(stringResource(R.string.downloading, (status.progress * 100).toInt()))
            LinearProgressIndicator(progress = { status.progress }, modifier = Modifier.fillMaxWidth())
        }
        is UpdateStatus.ReadyToInstall -> {
            if (state.needsInstallPermission) Text(stringResource(R.string.allow_installs))
            Button(onClick = onInstall) { Text(stringResource(R.string.install_update, status.update.versionName)) }
        }
    }
}
