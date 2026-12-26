package com.scrabblelens.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.scrabblelens.app.R
import com.scrabblelens.app.camera.HandModels
import com.scrabblelens.app.camera.PhotoLoader
import com.scrabblelens.app.camera.toRgbImage
import com.scrabblelens.app.data.Game
import com.scrabblelens.app.live.LivePhase
import com.scrabblelens.app.live.LiveWatcher
import com.scrabblelens.app.live.Voice
import java.util.concurrent.Executors

/** Time between two looks for a hand; more often only costs battery. */
private const val LOOK_EVERY_MS = 180L

/**
 * The camera stays on the board. After the OK sign it takes the photo by itself; the points are
 * said aloud.
 */
@Composable
fun LiveScreen(
    game: Game,
    state: LiveState,
    scans: Int,
    problem: ScanProblem?,
    counted: CountedMove?,
    onCapture: () -> Unit,
    onPhoto: (Uri) -> Unit,
    onFailed: () -> Unit,
    onCheck: () -> Unit,
    onDiscard: () -> Unit,
    onTakeBack: () -> Unit,
    onPass: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var allowed by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { if (!allowed) askCamera.launch(Manifest.permission.CAMERA) }

    val paused by rememberUpdatedState(state.capturing || scans > 0)
    var phase by remember { mutableStateOf(LivePhase.Watching) }
    var gesturesFailed by remember { mutableStateOf(false) }
    val cameraController = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        }
    }

    fun takePhoto() {
        val file = PhotoLoader.newCapture(context)
        cameraController.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) = onPhoto(Uri.fromFile(file))
                override fun onError(exception: ImageCaptureException) {
                    file.delete()
                    onFailed()
                }
            },
        )
    }
    // Every request, by a sign, the button or for a second try, takes one photo
    val currentTakePhoto by rememberUpdatedState(::takePhoto)
    val currentCapture by rememberUpdatedState(onCapture)
    var taken by remember { mutableStateOf(state.shots) }
    LaunchedEffect(state.shots) {
        if (state.shots != taken) {
            taken = state.shots
            currentTakePhoto()
        }
    }

    DisposableEffect(allowed, lifecycleOwner) {
        val worker = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        var models: HandModels? = null
        if (allowed) {
            val watcher = LiveWatcher()
            var broken = false
            var last = 0L
            cameraController.setImageAnalysisAnalyzer(worker) { frame ->
                frame.use {
                    val now = SystemClock.elapsedRealtime()
                    if (broken || now - last < LOOK_EVERY_MS) return@use
                    last = now
                    try {
                        val hands = models ?: HandModels(context).also { models = it }
                        val image = frame.toBitmap().toRgbImage()
                        val fire = watcher.onFrame(image, hands.detector.look(image), now, paused)
                        val seen = watcher.phase
                        main.execute {
                            phase = seen
                            if (fire) currentCapture()
                        }
                    } catch (_: Throwable) { // also a missing native library: the button still works
                        broken = true
                        main.execute { gesturesFailed = true }
                    }
                }
            }
            cameraController.bindToLifecycle(lifecycleOwner)
        }
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            cameraController.clearImageAnalysisAnalyzer()
            cameraController.unbind()
            worker.execute { models?.close() }
            worker.shutdown()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (allowed) {
            AndroidView(
                factory = {
                    PreviewView(it).apply {
                        scaleType = PreviewView.ScaleType.FIT_CENTER
                        controller = cameraController
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        Row(
            Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = Color.White)
            }
            game.players.forEachIndexed { i, name ->
                val current = i == game.currentPlayer
                Text(
                    "$name ${game.score(i)}",
                    Modifier.weight(1f).padding(horizontal = 4.dp),
                    color = if (current) BoardColors.newTile else Color.White,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.6f))
                .navigationBarsPadding().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (problem != null) ProblemCard(problem, scans, onCheck, onDiscard)
            if (counted != null) CountedCard(counted, onTakeBack)
            val message = when {
                !allowed -> R.string.live_camera_denied
                problem != null -> null
                paused -> R.string.reading_board
                gesturesFailed -> R.string.live_no_gestures
                phase == LivePhase.HandAway -> R.string.live_hand_away
                else -> R.string.live_hint
            }
            if (message != null) {
                Text(
                    stringResource(message), color = Color.White, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            val speechNote = when {
                state.speech == null -> null
                state.speech.voice == null -> R.string.live_no_voice
                state.speech.muted -> R.string.live_muted
                state.speech.voice == Voice.English -> R.string.live_english_voice
                else -> null
            }
            if (speechNote != null) {
                Text(
                    stringResource(speechNote), color = Color.White, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (allowed) {
                    Button(onClick = onCapture, enabled = !paused, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.live_count_now))
                    }
                } else {
                    Button(
                        onClick = { askCamera.launch(Manifest.permission.CAMERA) }, modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.allow_camera)) }
                }
                OutlinedButton(onClick = onPass, enabled = !paused, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.pass_turn))
                }
            }
        }
    }
}
