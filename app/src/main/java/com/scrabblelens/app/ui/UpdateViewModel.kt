package com.scrabblelens.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.scrabblelens.app.BuildConfig
import com.scrabblelens.app.data.Store
import com.scrabblelens.app.update.AppUpdate
import com.scrabblelens.app.update.AppUpdater
import com.scrabblelens.app.update.NoAccessException
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    data object NoBuild : UpdateStatus
    data object NoAccess : UpdateStatus
    data class Available(val update: AppUpdate) : UpdateStatus
    data class Downloading(val update: AppUpdate, val progress: Float) : UpdateStatus
    data class ReadyToInstall(val update: AppUpdate, val apk: File) : UpdateStatus
    data class Failed(val message: String) : UpdateStatus
}

data class UpdateUiState(
    val status: UpdateStatus = UpdateStatus.Idle,
    val token: String = "",
    /** Shown after sending the user to allow installs from this app. */
    val needsInstallPermission: Boolean = false,
    /** Debug builds have their own package id, so a release APK would not update them. */
    val supported: Boolean = !BuildConfig.DEBUG,
)

class UpdateViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val _state = MutableStateFlow(UpdateUiState(token = store.githubToken))
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        // A quiet check at start: only a found update shows up (banner on the game screen)
        if (_state.value.supported) check(quiet = true)
    }

    fun saveToken(token: String) {
        store.githubToken = token.trim()
        _state.update { it.copy(token = token.trim()) }
        if (_state.value.supported) check()
    }

    fun check(quiet: Boolean = false) {
        job?.cancel()
        if (!quiet) setStatus(UpdateStatus.Checking)
        job = viewModelScope.launch {
            val status = attempt {
                val latest = AppUpdater.latest(_state.value.token)
                when {
                    latest == null -> UpdateStatus.NoBuild
                    AppUpdater.isNewer(latest) -> UpdateStatus.Available(latest)
                    else -> UpdateStatus.UpToDate
                }
            }
            if (!quiet || status is UpdateStatus.Available) setStatus(status)
        }
    }

    fun download() {
        val update = (_state.value.status as? UpdateStatus.Available)?.update ?: return
        job?.cancel()
        setStatus(UpdateStatus.Downloading(update, 0f))
        job = viewModelScope.launch {
            val status = attempt {
                val apk = AppUpdater.download(getApplication(), update, _state.value.token) {
                    setStatus(UpdateStatus.Downloading(update, it))
                }
                UpdateStatus.ReadyToInstall(update, apk)
            }
            setStatus(status)
            if (status is UpdateStatus.ReadyToInstall) install()
        }
    }

    /** Opens the system installer; first asks the user to allow installs if needed. */
    fun install() {
        val ready = _state.value.status as? UpdateStatus.ReadyToInstall ?: return
        val context = getApplication<Application>()
        val allowed = AppUpdater.canInstall(context)
        _state.update { it.copy(needsInstallPermission = !allowed) }
        context.startActivity(
            if (allowed) AppUpdater.installIntent(context, ready.apk) else AppUpdater.allowInstallsIntent(context)
        )
    }

    private fun setStatus(status: UpdateStatus) = _state.update { it.copy(status = status) }

    private suspend fun attempt(block: suspend () -> UpdateStatus): UpdateStatus = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: NoAccessException) {
        UpdateStatus.NoAccess
    } catch (e: Exception) {
        UpdateStatus.Failed(e.message ?: e.javaClass.simpleName)
    }
}
