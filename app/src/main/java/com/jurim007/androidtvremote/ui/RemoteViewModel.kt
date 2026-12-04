package com.jurim007.androidtvremote.ui

import com.jurim007.androidtvremote.data.net.actionFailureMessage
import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jurim007.androidtvremote.data.AppShortcutPreferences
import com.jurim007.androidtvremote.data.TvRemoteRouter
import com.jurim007.androidtvremote.domain.PressAndHoldController
import com.jurim007.androidtvremote.domain.RemoteCommand
import com.jurim007.androidtvremote.domain.RemoteOption
import com.jurim007.androidtvremote.data.protocol.TvRemoteProtocol
import com.jurim007.androidtvremote.domain.TvAppCatalog
import com.jurim007.androidtvremote.domain.TvAppShortcut
import com.jurim007.androidtvremote.domain.TvConnectionPhase
import com.jurim007.androidtvremote.domain.TvConnectionState
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvPlatform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RemoteViewModel(application: Application) : AndroidViewModel(application) {
    private val remoteController = TvRemoteRouter(application)
    private val pressAndHoldController =
        PressAndHoldController(remoteController)
    private val shortcutPreferences = AppShortcutPreferences(application)
    private val operationMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private var voiceJob: Job? = null
    private var connectJob: Job? = null
    @Volatile private var inBackground = false
    private var stopRecording: CompletableDeferred<Unit>? = null
    private val mutableVoiceState = MutableStateFlow(VoiceState.IDLE)
    internal val voiceState = mutableVoiceState.asStateFlow()

    internal val remoteLayout = shortcutPreferences.remoteLayout.stateIn(
        viewModelScope, SharingStarted.Eagerly, null,
    )
    val discoveredDevices = remoteController.discoveredDevices
    val connectionState = remoteController.connectionState
    val tclInputsTvIds = shortcutPreferences.tclInputsTvIds.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptySet(),
    )
    val messages = merge(remoteController.messages, operationMessages)

    init {
        viewModelScope.launch {
            val saved = shortcutPreferences.savedTvs.first()
            val selectedId = shortcutPreferences.selectedTvId.first()
            saved.firstOrNull { it.id == selectedId }?.let(::connect)
        }
        viewModelScope.launch {
            connectionState.collect { state ->
                saveDetectedShortcuts(state)
                saveDetectedGoogleTv(state)
            }
        }
    }

    /** The shortcuts "Restore defaults" uses for a TV, detected from its apps when possible. */
    internal fun defaultShortcuts(device: TvDevice?, state: TvConnectionState): List<TvAppShortcut> =
        TvAppCatalog.defaultShortcuts(
            device?.platform ?: TvPlatform.ANDROID_TV,
            state.installedApps?.takeIf { state.device?.id == device?.id },
        )

    /** Remembers whether a connected Android-based TV is Google TV, for its badge. */
    private suspend fun saveDetectedGoogleTv(state: TvConnectionState) {
        val device = state.device ?: return
        val googleTv = state.detectedGoogleTv ?: return
        if (device.platform != TvPlatform.ANDROID_TV) return
        try {
            shortcutPreferences.setGoogleTv(device.id, googleTv)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not save the TV type", error)
        }
    }

    /** Gives a newly connected TV that lists its apps shortcuts for the apps it actually has. */
    private suspend fun saveDetectedShortcuts(state: TvConnectionState) {
        val device = state.device ?: return
        if (state.phase != TvConnectionPhase.CONNECTED || device.platform == TvPlatform.ANDROID_TV) return
        if (state.installedApps == null) return
        try {
            if (!shortcutPreferences.hasSavedShortcuts(device.id)) {
                shortcutPreferences.saveShortcuts(device.id, defaultShortcuts(device, state))
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            reportFailure("Could not save the TV’s app shortcuts", error)
        }
    }

    fun send(command: RemoteCommand) {
        val device = connectionState.value.device
        val tvCommand = if (command == RemoteCommand.Source && device?.platform == TvPlatform.ANDROID_TV &&
            device.id in tclInputsTvIds.value
        ) {
            RemoteCommand.LaunchApp("com.tcl.suspension")
        } else {
            command
        }
        remoteController.send(tvCommand)
    }

    fun setTclInputsEnabled(deviceId: String, enabled: Boolean) {
        viewModelScope.launch {
            try {
                shortcutPreferences.setTclInputsEnabled(deviceId, enabled)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                reportFailure("Could not save the Source setting", error)
            }
        }
    }

    fun saveShortcuts(tvId: String?, shortcuts: List<TvAppShortcut>) {
        viewModelScope.launch {
            try {
                shortcutPreferences.saveShortcuts(tvId, shortcuts)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                reportFailure("Could not save TV app shortcuts", error)
            }
        }
    }

    fun setTouchpadEnabled(enabled: Boolean) {
        viewModelScope.launch {
            try {
                shortcutPreferences.setTouchpadEnabled(enabled)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                reportFailure("Could not save the remote setting", error)
            }
        }
    }

    fun setRemoteOption(option: RemoteOption, enabled: Boolean) {
        viewModelScope.launch {
            try {
                shortcutPreferences.setRemoteOption(option, enabled)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                reportFailure("Could not save the remote setting", error)
            }
        }
    }

    fun restoreRemoteDefaults(tvId: String?) {
        viewModelScope.launch {
            try {
                shortcutPreferences.restoreRemoteDefaults(tvId)
                saveDetectedShortcuts(connectionState.value)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                reportFailure("Could not restore remote defaults", error)
            }
        }
    }

    fun canUsePhoneVolume(): Boolean {
        val state = connectionState.value
        val required = TvRemoteProtocol.FEATURE_KEY or TvRemoteProtocol.FEATURE_VOLUME
        return RemoteOption.PHONE_VOLUME in remoteLayout.value?.options.orEmpty() &&
            state.phase == TvConnectionPhase.CONNECTED &&
            state.supportedFeatures and required == required
    }

    fun startVoice() {
        if (voiceJob?.isCompleted == false || RemoteOption.MICROPHONE !in remoteLayout.value?.options.orEmpty()) return
        val stop = CompletableDeferred<Unit>()
        stopRecording = stop
        mutableVoiceState.value = VoiceState.STARTING
        voiceJob = viewModelScope.launch {
            try {
                pressAndHoldController.stop()
                remoteController.sendMicrophoneAudio(
                    stop,
                    onListening = { mutableVoiceState.value = VoiceState.LISTENING },
                    onFinishing = { mutableVoiceState.value = VoiceState.FINISHING },
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                reportFailure("Microphone unavailable", error)
            } finally {
                stopRecording = null
                mutableVoiceState.value = VoiceState.IDLE
            }
        }
    }

    fun stopVoice() {
        stopRecording?.complete(Unit)
    }

    fun cancelVoice() {
        voiceJob?.cancel()
    }

    fun microphonePermissionDenied() {
        operationMessages.tryEmit("Allow microphone access to use voice search.")
    }

    /** Restores the connection right away when the app returns from the background. */
    fun onAppForeground() {
        inBackground = false
        viewModelScope.launch {
            val state = connectionState.value
            if (state.phase == TvConnectionPhase.ERROR && !state.needsPairing) {
                // Reconnecting gave up while the phone was locked; try the selected TV again now.
                val selectedId = shortcutPreferences.selectedTvId.first()
                shortcutPreferences.savedTvs.first().firstOrNull { it.id == selectedId }?.let(::connect)
            } else {
                remoteController.checkConnection()
            }
        }
    }

    fun startHolding(command: RemoteCommand) {
        pressAndHoldController.start(command)
    }

    fun stopHolding() {
        pressAndHoldController.stop()
    }

    fun startDiscovery() {
        remoteController.startDiscovery()
    }

    fun stopDiscovery() {
        remoteController.stopDiscovery()
    }

    fun beginPairing(device: TvDevice) {
        cancelRelocation()
        viewModelScope.launch {
            try {
                val paired = remoteController.beginPairing(device)
                if (paired != null) {
                    // webOS and Samsung TVs approve the connection on screen, and Roku needs no pairing.
                    shortcutPreferences.saveTv(paired)
                    remoteController.connect(paired)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (connectionState.value.phase != TvConnectionPhase.ERROR) {
                    reportFailure("Could not start TV pairing", error)
                }
            }
        }
    }

    fun completePairing(pin: String, deviceName: String) {
        viewModelScope.launch {
            try {
                val device = remoteController.completePairing(pin, deviceName)
                shortcutPreferences.saveTv(device)
                remoteController.connect(device)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (connectionState.value.phase != TvConnectionPhase.ERROR) {
                    reportFailure("Could not save or connect to the TV", error)
                }
            }
        }
    }

    fun cancelPairing() {
        viewModelScope.launch {
            remoteController.cancelPendingPairing()
        }
    }

    fun connect(device: TvDevice) {
        // A search for a TV that moved is abandoned once another connection is asked for.
        cancelRelocation()
        connectJob = viewModelScope.launch {
            try {
                if (shortcutPreferences.selectTv(device.id)) {
                    val connected = remoteController.connectOrRelocate(device, maySearch = { !inBackground }) { moved ->
                        shortcutPreferences.relocateTv(device, moved)
                    }
                    rememberIdentity(connected)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (connectionState.value.phase != TvConnectionPhase.ERROR) {
                    reportFailure("Could not connect to the TV", error)
                }
            }
        }
    }

    /** Stops any search for a TV that moved; none starts again until the app returns. */
    fun onAppBackground() {
        inBackground = true
        cancelRelocation()
    }

    /** Stops searching for a TV that moved. */
    private fun cancelRelocation() {
        if (remoteController.isRelocating) connectJob?.cancel()
    }

    /** Fills in the stable identifier of a TV saved before it was recorded, after it connects. */
    private suspend fun rememberIdentity(device: TvDevice) {
        if (device.stableId != null || connectionState.value.phase != TvConnectionPhase.CONNECTED) return
        try {
            remoteController.identify(device)?.let { shortcutPreferences.setDeviceId(device.id, it) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not read the TV's identifier", error)
        }
    }

    fun renameTv(deviceId: String, name: String) {
        viewModelScope.launch {
            try {
                shortcutPreferences.renameTv(deviceId, name)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                reportFailure("Could not rename the TV", error)
            }
        }
    }

    fun removeTv(deviceId: String) {
        viewModelScope.launch {
            try {
                shortcutPreferences.removeTv(deviceId)
                if (connectionState.value.device?.id == deviceId) {
                    remoteController.disconnect()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                reportFailure("Could not remove the saved TV", error)
            }
        }
    }

    private fun reportFailure(action: String, error: Exception) {
        Log.e(TAG, action, error)
        operationMessages.tryEmit(actionFailureMessage(action, error))
    }

    override fun onCleared() {
        pressAndHoldController.stop()
        remoteController.close()
        super.onCleared()
    }

    private companion object {
        const val TAG = "TVControl"
    }
}

internal enum class VoiceState { IDLE, STARTING, LISTENING, FINISHING }
