package com.scrabblelens.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.scrabblelens.app.R
import com.scrabblelens.app.game.Board

@Composable
fun AppRoot() {
    val gameViewModel: GameViewModel = viewModel()
    val updateViewModel: UpdateViewModel = viewModel()
    val state by gameViewModel.state.collectAsStateWithLifecycle()
    val update by updateViewModel.state.collectAsStateWithLifecycle()

    BackHandler(enabled = state.screen != Screen.Game, onBack = gameViewModel::back)
    val game = state.game
    when (val screen = state.screen) {
        Screen.Settings -> SettingsScreen(
            state = update,
            values = state.values,
            onValues = gameViewModel::setLetterValues,
            autoCount = state.autoCount,
            onAutoCount = gameViewModel::setAutoCount,
            onBack = gameViewModel::back,
            onCheck = { updateViewModel.check() },
            onDownload = updateViewModel::download,
            onInstall = updateViewModel::install,
        )
        Screen.Game ->
            if (game == null) {
                SetupScreen(
                    joining = state.joining,
                    onStart = gameViewModel::startGame,
                    onJoin = gameViewModel::joinGame,
                    onSettings = gameViewModel::openSettings,
                )
            } else {
                GameScreen(
                    game = game,
                    values = state.values,
                    scans = state.scans,
                    problem = state.problem,
                    counted = state.counted,
                    onCheck = gameViewModel::openProblem,
                    onDiscard = gameViewModel::discardPhoto,
                    onTakeBack = gameViewModel::takeBackCounted,
                    newVersion = (update.status as? UpdateStatus.Available)?.update?.versionName,
                    onScan = gameViewModel::openCamera,
                    onLive = gameViewModel::openLive,
                    onEnterByHand = gameViewModel::enterByHand,
                    onSuggest = gameViewModel::openSuggestions,
                    onPass = gameViewModel::pass,
                    onUndo = gameViewModel::undo,
                    onNewGame = gameViewModel::endGame,
                    onSettings = gameViewModel::openSettings,
                )
            }
        Screen.Live -> if (game != null) {
            LiveScreen(
                game = game,
                state = state.live ?: LiveState(),
                scans = state.scans,
                problem = state.problem,
                counted = state.counted,
                onCapture = gameViewModel::liveCapture,
                onPhoto = gameViewModel::livePhoto,
                onFailed = gameViewModel::livePhotoFailed,
                onCheck = gameViewModel::openProblem,
                onDiscard = gameViewModel::discardPhoto,
                onTakeBack = gameViewModel::takeBackCounted,
                onPass = gameViewModel::pass,
                onBack = gameViewModel::back,
            )
        }
        is Screen.Suggest -> SuggestScreen(
            board = game?.board ?: Board.EMPTY,
            values = state.values,
            rack = state.rack,
            state = screen,
            onRack = gameViewModel::setRack,
            onFind = gameViewModel::findWords,
            onSelect = gameViewModel::selectSuggestion,
            onPlay = gameViewModel::playSuggestion,
            onBack = gameViewModel::back,
        )
        is Screen.Camera -> CameraScreen(
            busy = screen.busy,
            failed = screen.failed,
            joining = state.joining != null,
            onStarted = gameViewModel::photoStarted,
            onFailed = gameViewModel::photoFailed,
            onPhoto = gameViewModel::scan,
            onBack = gameViewModel::back,
        )
        is Screen.Corners -> state.photo?.let { photo ->
            CornersScreen(
                photo = photo,
                corners = screen.corners,
                busy = screen.busy,
                onMove = gameViewModel::moveCorner,
                onDone = gameViewModel::readWithCorners,
                onBack = gameViewModel::back,
            )
        }
        is Screen.Check -> ReviewScreen(
            review = screen.review,
            hasPhoto = state.photo != null || state.problem != null,
            onSetTile = gameViewModel::setTile,
            onConfirm = gameViewModel::confirm,
            onScanAgain = gameViewModel::scanAgain,
            onFixGrid = gameViewModel::fixGrid,
            onBack = gameViewModel::back,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            }
        },
        actions = actions,
    )
}
