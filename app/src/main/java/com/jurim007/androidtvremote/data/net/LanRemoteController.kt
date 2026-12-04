package com.jurim007.androidtvremote.data.net

import android.os.SystemClock
import android.util.Log
import com.jurim007.androidtvremote.domain.RemoteCommand
import com.jurim007.androidtvremote.domain.RemoteController
import com.jurim007.androidtvremote.domain.TvConnectionPhase
import com.jurim007.androidtvremote.domain.TvConnectionState
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvInstalledApp
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** A command the TV refused; [message] is shown to the user as is. */
internal class TvCommandException(message: String) : IOException(message)

/** Thrown when the TV no longer accepts the saved pairing. */
internal class TvPairingRequiredException(message: String = "The TV no longer accepts this remote.") :
    IOException(message)

/**
 * The connection lifecycle shared by TVs controlled over the local network (Samsung, Roku):
 * connecting, reconnecting, waking with Wake-on-LAN, a command queue, and hold-to-repeat.
 * Subclasses supply the protocol through [openSession], [perform] and [performHold].
 */
internal abstract class LanRemoteController<S : LanRemoteController.Session> : RemoteController {
    /** One open connection to a TV. */
    interface Session {
        val device: TvDevice
        val installedApps: List<TvInstalledApp>?
        fun close()
    }

    protected val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val outgoing = Channel<OutgoingAction<S>>(Channel.BUFFERED)

    protected val mutableConnectionState = MutableStateFlow(TvConnectionState())
    override val connectionState: StateFlow<TvConnectionState> = mutableConnectionState.asStateFlow()
    private val mutableMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override val messages: SharedFlow<String> = mutableMessages.asSharedFlow()

    private val lock = Any()
    private var session: S? = null
    private var connectionGeneration = 0L
    private var reconnectJob: Job? = null
    @Volatile
    private var waking = false
    @Volatile
    private var lastDevice: TvDevice? = null
    @Volatile
    private var powerOffRequestedAt = 0L
    private var heldCommand: RemoteCommand? = null
    @Volatile
    private var activeHoldId: Long? = null
    @Volatile
    private var pairingGeneration = 0L

    protected abstract val tag: String

    /** The remote features (TvRemoteProtocol.FEATURE_*) a connected [device] supports. */
    protected abstract fun supportedFeatures(device: TvDevice): Int

    /** Opens a connection. [onClosed] must be called if the connection later drops. */
    protected abstract suspend fun openSession(device: TvDevice, onClosed: (S, Throwable) -> Unit): S

    /** Pairs with a TV; [onPrompt] is called once the TV is showing its approval prompt. */
    protected abstract suspend fun pair(device: TvDevice, onPrompt: () -> Unit): TvDevice

    /** Closes a pairing attempt that is waiting for the TV. */
    protected abstract fun cancelPairingConnection()

    /** Sends one press of [command]. Throw [TvCommandException] to show the TV's refusal. */
    protected abstract suspend fun perform(session: S, command: RemoteCommand)

    /** Presses or releases [command] for hold-to-repeat, or returns false if it can't be held. */
    protected abstract suspend fun performHold(session: S, command: RemoteCommand, down: Boolean): Boolean

    /** Whether [command] can be held. */
    protected abstract fun canHold(command: RemoteCommand): Boolean

    /** Returns false when the TV stopped answering. */
    protected abstract suspend fun isAlive(session: S): Boolean

    /** Called once a Wake-on-LAN attempt has connected, such as to switch on a TV in standby. */
    protected open suspend fun afterWake(session: S) = Unit

    /** A message for a failed connection; subclasses explain TV settings that block control. */
    protected open fun describeFailure(device: TvDevice, error: Throwable): String =
        "Could not connect to ${device.name}: ${error.message ?: "connection failed"}"

    override suspend fun beginPairing(device: TvDevice): TvDevice = withContext(Dispatchers.IO) {
        stopDiscovery()
        disconnect()
        cancelPairingConnection()
        val attempt = ++pairingGeneration
        mutableConnectionState.value = TvConnectionState(
            phase = TvConnectionPhase.PAIRING,
            device = device,
            message = "Connecting to ${device.name}…",
        )
        try {
            val paired = pair(device) {
                if (attempt == pairingGeneration) {
                    mutableConnectionState.value = TvConnectionState(
                        phase = TvConnectionPhase.PAIRING,
                        device = device,
                        message = "Accept the connection request on ${device.name} using the TV’s remote.",
                    )
                }
            }
            if (attempt != pairingGeneration) throw CancellationException("TV pairing was cancelled.")
            mutableConnectionState.value = TvConnectionState(
                phase = TvConnectionPhase.DISCONNECTED,
                device = paired,
                message = "TV pairing completed.",
            )
            paired
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (attempt != pairingGeneration) throw CancellationException("TV pairing was cancelled.")
            setError(
                if (error is TvCommandException) error.message.orEmpty()
                else "Could not pair with ${device.name}: ${error.message ?: "connection failed"}",
                device,
            )
            throw error
        }
    }

    override suspend fun completePairing(pin: String, deviceName: String): TvDevice =
        throw IllegalStateException("This TV is paired by accepting the request on the TV.")

    override suspend fun cancelPendingPairing() {
        pairingGeneration += 1
        cancelPairingConnection()
        if (mutableConnectionState.value.phase == TvConnectionPhase.PAIRING) {
            mutableConnectionState.value = TvConnectionState()
        }
    }

    override suspend fun connect(device: TvDevice) = withContext(Dispatchers.IO) {
        lastDevice = device
        val generation = synchronized(lock) {
            val old = resetLocked()
            old?.close()
            mutableConnectionState.value = TvConnectionState(
                phase = TvConnectionPhase.CONNECTING,
                device = device,
                message = "Connecting to ${device.name}…",
            )
            connectionGeneration
        }
        try {
            establish(device, generation)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            synchronized(lock) {
                if (generation != connectionGeneration) return@withContext
                Log.w(tag, "Could not connect to ${device.name}", error)
                if (error.requiresNewPairing()) setPairingRequired(device) else setError(describeFailure(device, error), device)
            }
            throw error
        }
    }

    private suspend fun establish(device: TvDevice, generation: Long) {
        val opened = openSession(device, ::handleSessionClosed)
        synchronized(lock) {
            if (generation != connectionGeneration) {
                opened.close()
                return
            }
            session = opened
            reconnectJob = null
            Log.i(tag, "Connected to ${device.name}")
            mutableConnectionState.value = TvConnectionState(
                phase = TvConnectionPhase.CONNECTED,
                device = device,
                supportedFeatures = supportedFeatures(device),
                installedApps = opened.installedApps,
            )
        }
    }

    override suspend fun disconnect() {
        synchronized(lock) { resetLocked() }?.close()
    }

    private fun resetLocked(): S? {
        connectionGeneration += 1
        waking = false
        clearHoldLocked()
        reconnectJob?.cancel()
        reconnectJob = null
        val old = session
        session = null
        mutableConnectionState.value = TvConnectionState()
        return old
    }

    /** Called when a connection drops; reconnects unless the TV was just turned off. */
    protected fun handleSessionClosed(closed: S, error: Throwable) {
        synchronized(lock) {
            if (session !== closed) return
            session = null
            clearHoldLocked()
            val device = closed.device
            Log.w(tag, "Connection to ${device.name} dropped", error)
            when {
                error.requiresNewPairing() -> setPairingRequired(device)
                SystemClock.elapsedRealtime() - powerOffRequestedAt < POWER_OFF_GRACE_MS -> {
                    connectionGeneration += 1
                    mutableConnectionState.value = TvConnectionState(
                        phase = TvConnectionPhase.DISCONNECTED,
                        device = device,
                        message = "${device.name} is off.",
                    )
                }
                else -> {
                    val generation = connectionGeneration
                    mutableConnectionState.value = TvConnectionState(
                        phase = TvConnectionPhase.CONNECTING,
                        device = device,
                        message = "Reconnecting to ${device.name}…",
                    )
                    reconnectJob = scope.launch { reconnect(device, generation, MAX_RECONNECT_ATTEMPTS, immediate = false) }
                }
            }
        }
        closed.close()
    }

    /**
     * Notes that the TV was just turned off but stays connected, for TVs that keep answering in
     * standby. If the connection drops soon after, the TV is shown as off instead of reconnecting.
     */
    protected fun notePowerOff() {
        powerOffRequestedAt = SystemClock.elapsedRealtime()
    }

    /** Lets go of the TV right after turning it off, so the next Power press wakes it. */
    protected fun releaseAfterPowerOff(current: S) {
        powerOffRequestedAt = SystemClock.elapsedRealtime()
        synchronized(lock) {
            if (session !== current) return
            session = null
            clearHoldLocked()
            connectionGeneration += 1
            mutableConnectionState.value = TvConnectionState(
                phase = TvConnectionPhase.DISCONNECTED,
                device = current.device,
                message = "${current.device.name} is off.",
            )
        }
        current.close()
    }

    private suspend fun reconnect(device: TvDevice, generation: Long, attempts: Int, immediate: Boolean) {
        for (attempt in 1..attempts) {
            if (!immediate || attempt > 1) delay(RECONNECT_DELAY_MS * minOf(attempt, 3))
            try {
                establish(device, generation)
                return
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(tag, "Reconnect attempt $attempt failed", error)
                if (error.requiresNewPairing()) {
                    synchronized(lock) {
                        if (generation == connectionGeneration) {
                            reconnectJob = null
                            setPairingRequired(device)
                        }
                    }
                    return
                }
            }
        }
        synchronized(lock) {
            if (generation == connectionGeneration) {
                reconnectJob = null
                setError("Could not reconnect to ${device.name}.", device)
            }
        }
    }

    override fun checkConnection() {
        val current = synchronized(lock) {
            session ?: run {
                val device = mutableConnectionState.value.device
                if (device != null && !waking && reconnectJob?.isActive == true) {
                    reconnectJob?.cancel()
                    val generation = connectionGeneration
                    reconnectJob = scope.launch { reconnect(device, generation, MAX_RECONNECT_ATTEMPTS, immediate = true) }
                }
                return
            }
        }
        scope.launch {
            val alive = withTimeoutOrNull(LIVENESS_TIMEOUT_MS) {
                try {
                    isAlive(current)
                } catch (error: IOException) {
                    false
                }
            } ?: false
            if (!alive) handleSessionClosed(current, IOException("The TV stopped responding."))
        }
    }

    override fun send(command: RemoteCommand) {
        val current = session
        if (current == null) {
            val device = lastDevice
            if (command == RemoteCommand.Power && device != null) {
                wake(device)
            } else {
                emitMessage("Connect to a paired TV before sending commands.")
            }
            return
        }
        if (outgoing.trySend(OutgoingAction(current, command, HoldStage.NONE)).isFailure) {
            emitMessage("The command could not be queued.")
        }
    }

    override fun startHolding(command: RemoteCommand, holdId: Long) {
        if (!canHold(command)) {
            emitMessage("That action cannot be held.")
            return
        }
        synchronized(lock) {
            val current = session ?: run {
                emitMessage("Connect to a paired TV before sending commands.")
                return
            }
            releaseHeldKeyLocked()
            if (outgoing.trySend(OutgoingAction(current, command, HoldStage.DOWN)).isFailure) {
                emitMessage("The button press could not be queued.")
                return
            }
            heldCommand = command
            activeHoldId = holdId
        }
    }

    override fun stopHolding(holdId: Long) {
        synchronized(lock) {
            if (activeHoldId == holdId) clearHoldLocked()
        }
    }

    private fun clearHoldLocked() {
        releaseHeldKeyLocked()
        activeHoldId = null
    }

    private fun releaseHeldKeyLocked() {
        val command = heldCommand ?: return
        heldCommand = null
        session?.let { outgoing.trySend(OutgoingAction(it, command, HoldStage.UP)) }
    }

    override fun close() {
        pairingGeneration += 1
        cancelPairingConnection()
        stopDiscovery()
        val old = synchronized(lock) {
            scope.cancel()
            resetLocked()
        }
        old?.close()
        outgoing.close()
    }

    init {
        scope.launch {
            for (action in outgoing) process(action)
        }
    }

    private suspend fun process(action: OutgoingAction<S>) {
        if (synchronized(lock) { action.session !== session }) return
        try {
            when (action.stage) {
                HoldStage.NONE -> perform(action.session, action.command)
                HoldStage.DOWN -> if (!performHold(action.session, action.command, down = true)) {
                    perform(action.session, action.command)
                }
                HoldStage.UP -> performHold(action.session, action.command, down = false)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: TvCommandException) {
            Log.w(tag, "The TV rejected ${action.command}: ${error.message}")
            emitMessage(error.message.orEmpty())
        } catch (error: IOException) {
            Log.w(tag, "Could not send ${action.command}", error)
            handleSessionClosed(action.session, error)
        }
    }

    /** Sends Wake-on-LAN on every attempt, since a TV that is still shutting down ignores it. */
    private fun wake(device: TvDevice) {
        if (device.macAddresses.isEmpty()) {
            emitMessage("Turn the TV on with its own remote, then connect again.")
            return
        }
        val generation = synchronized(lock) {
            resetLocked()?.close()
            mutableConnectionState.value = TvConnectionState(
                phase = TvConnectionPhase.CONNECTING,
                device = device,
                message = "Turning on ${device.name}…",
            )
            waking = true
            connectionGeneration
        }
        powerOffRequestedAt = 0L
        val job = scope.launch {
            try {
                wakeAndConnect(device, generation)
            } finally {
                synchronized(lock) { if (generation == connectionGeneration) waking = false }
            }
        }
        synchronized(lock) {
            if (generation == connectionGeneration) reconnectJob = job else job.cancel()
        }
    }

    private suspend fun wakeAndConnect(device: TvDevice, generation: Long) {
        repeat(WAKE_ATTEMPTS) { attempt ->
            try {
                WakeOnLan.send(device.host, device.macAddresses)
            } catch (error: IOException) {
                Log.w(tag, "Could not send Wake-on-LAN", error)
            }
            delay(WAKE_ATTEMPT_DELAY_MS)
            try {
                establish(device, generation)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.d(tag, "Wake attempt ${attempt + 1} did not connect", error)
                if (error.requiresNewPairing()) {
                    synchronized(lock) {
                        if (generation == connectionGeneration) {
                            reconnectJob = null
                            setPairingRequired(device)
                        }
                    }
                    return
                }
                return@repeat
            }
            val current = synchronized(lock) { session?.takeIf { generation == connectionGeneration } } ?: return
            try {
                afterWake(current)
            } catch (error: IOException) {
                Log.w(tag, "Could not finish turning the TV on", error)
            }
            return
        }
        synchronized(lock) {
            if (generation == connectionGeneration) {
                reconnectJob = null
                setError("Couldn’t turn on ${device.name}. Check that the TV can be turned on over the network in its settings.", device)
            }
        }
    }

    private fun setPairingRequired(device: TvDevice) {
        setError("Pair with ${device.name} again to reconnect.", device, needsPairing = true)
    }

    private fun setError(message: String, device: TvDevice? = null, needsPairing: Boolean = false) {
        mutableConnectionState.value = TvConnectionState(
            phase = TvConnectionPhase.ERROR,
            device = device ?: mutableConnectionState.value.device,
            message = message,
            needsPairing = needsPairing,
        )
        emitMessage(message)
    }

    protected fun emitMessage(message: String) {
        mutableMessages.tryEmit(message)
    }

    protected fun setDiscovering(active: Boolean) {
        mutableConnectionState.update { state ->
            when {
                active && state.phase in setOf(TvConnectionPhase.DISCONNECTED, TvConnectionPhase.ERROR) ->
                    TvConnectionState(TvConnectionPhase.DISCOVERING)
                !active && state.phase == TvConnectionPhase.DISCOVERING -> TvConnectionState()
                else -> state
            }
        }
    }

    private fun Throwable.requiresNewPairing(): Boolean = generateSequence(this) { it.cause }.any {
        it is TvPairingRequiredException || it is CertificateChangedException
    }

    private enum class HoldStage { NONE, DOWN, UP }

    private class OutgoingAction<S>(val session: S, val command: RemoteCommand, val stage: HoldStage)

    private companion object {
        const val RECONNECT_DELAY_MS = 2_000L
        const val MAX_RECONNECT_ATTEMPTS = 5
        const val WAKE_ATTEMPT_DELAY_MS = 3_000L
        const val WAKE_ATTEMPTS = 10
        const val POWER_OFF_GRACE_MS = 15_000L
        const val LIVENESS_TIMEOUT_MS = 2_500L
    }
}
