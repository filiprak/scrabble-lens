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
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.scrabblelens.app.BuildConfig
import com.scrabblelens.app.R

@Composable
fun SettingsScreen(
    state: UpdateUiState,
    onBack: () -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onSaveToken: (String) -> Unit,
) {
    Scaffold(topBar = { TopBar(stringResource(R.string.settings), onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.updates), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME))
            if (state.supported) {
                Update(state, onCheck, onDownload, onInstall)
            } else {
                Text(stringResource(R.string.debug_build), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Text(
                stringResource(R.string.github_token),
                Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(R.string.github_token_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Not saveable: the token must not end up in the saved instance state
            var token by remember { mutableStateOf(state.token) }
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            val saved = token.trim() == state.token
            OutlinedButton(onClick = { onSaveToken(token) }, enabled = !saved) {
                Text(stringResource(if (saved && token.isNotEmpty()) R.string.saved else R.string.save))
            }
        }
    }
}

@Composable
private fun Update(state: UpdateUiState, onCheck: () -> Unit, onDownload: () -> Unit, onInstall: () -> Unit) {
    val check = @Composable { Button(onClick = onCheck) { Text(stringResource(R.string.check_updates)) } }
    when (val status = state.status) {
        UpdateStatus.Idle -> check()
        UpdateStatus.Checking -> Text(stringResource(R.string.checking))
        UpdateStatus.UpToDate -> { Text(stringResource(R.string.up_to_date)); check() }
        UpdateStatus.NoBuild -> { Text(stringResource(R.string.no_build)); check() }
        UpdateStatus.NoAccess -> { Text(stringResource(R.string.no_access)); check() }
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
