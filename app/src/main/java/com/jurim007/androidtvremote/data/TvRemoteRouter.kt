package com.jurim007.androidtvremote.data

import android.content.Context
import com.jurim007.androidtvremote.data.roku.RokuRemoteController
import com.jurim007.androidtvremote.data.samsung.SamsungRemoteController
import com.jurim007.androidtvremote.data.webos.WebOsDiscovery
import com.jurim007.androidtvremote.data.webos.WebOsRemoteController
import com.jurim007.androidtvremote.domain.RemoteCommand
import com.jurim007.androidtvremote.domain.RemoteController
import com.jurim007.androidtvremote.domain.TvConnectionState
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvPlatform
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** Sends each TV to the controller for its platform and merges what they all report. */
class TvRemoteRouter(context: Context) : RemoteController {
    private val androidTv = AndroidTvRemoteController(context)
    private val controllers: Map<TvPlatform, RemoteController> = mapOf(
        TvPlatform.ANDROID_TV to androidTv,
        TvPlatform.WEBOS to WebOsRemoteController(context),
        TvPlatform.SAMSUNG to SamsungRemoteController(context),
        TvPlatform.ROKU to RokuRemoteController(context),
    )
    // Unconfined keeps the combined state in step with the controllers' own updates.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val activePlatform = MutableStateFlow(TvPlatform.ANDROID_TV)

    private val platforms = controllers.keys.toList()

    override val connectionState: StateFlow<TvConnectionState> =
        combine(activePlatform, combine(controllers.values.map { it.connectionState }) { it.toList() }) { platform, states ->
            states[platforms.indexOf(platform)]
        }.stateIn(scope, SharingStarted.Eagerly, androidTv.connectionState.value)

    override val discoveredDevices: StateFlow<List<TvDevice>> =
        combine(controllers.values.map { it.discoveredDevices }) { lists ->
            lists.flatMap { it }.distinctBy(TvDevice::id).sortedBy(TvDevice::name)
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val messages: SharedFlow<String> =
        merge(*controllers.values.map { it.messages }.toTypedArray()).shareIn(scope, SharingStarted.Eagerly)

    private val active: RemoteController
        get() = controller(activePlatform.value)

    private fun controller(platform: TvPlatform): RemoteController =
        controllers[platform] ?: throw IllegalStateException("${platform.displayName} TVs aren’t supported yet.")

    private suspend fun activate(platform: TvPlatform) {
        if (activePlatform.value == platform) return
        val previous = active
        previous.cancelPendingPairing()
        previous.disconnect()
        activePlatform.value = platform
    }

    /** Scans for every kind of TV at once; they're listed together under Nearby TVs. */
    override fun startDiscovery() {
        controllers.values.forEach(RemoteController::startDiscovery)
    }

    override fun stopDiscovery() {
        controllers.values.forEach(RemoteController::stopDiscovery)
    }

    override suspend fun beginPairing(device: TvDevice): TvDevice? {
        val platform = when {
            device.platform != TvPlatform.ANDROID_TV -> device.platform
            androidTv.discoveredDevices.value.any { it.id == device.id } -> TvPlatform.ANDROID_TV
            device.serverCertificateFingerprint != null -> TvPlatform.ANDROID_TV
            // Typed in by address: check which kind of TV answers there.
            else -> detectPlatform(device.host)
        }
        activate(platform)
        val port = when (platform) {
            TvPlatform.ANDROID_TV -> device.port
            TvPlatform.WEBOS -> TvDevice.WEBOS_PORT
            TvPlatform.SAMSUNG -> TvDevice.SAMSUNG_PORT
            TvPlatform.ROKU -> TvDevice.ROKU_PORT
        }
        return controller(platform).beginPairing(device.copy(port = port, platform = platform))
    }

    override suspend fun completePairing(pin: String, deviceName: String): TvDevice =
        active.completePairing(pin, deviceName)

    override suspend fun connect(device: TvDevice) {
        activate(device.platform)
        controller(device.platform).connect(device)
    }

    override suspend fun cancelPendingPairing() {
        controllers.values.forEach { it.cancelPendingPairing() }
    }

    override suspend fun disconnect() {
        active.disconnect()
    }

    override fun checkConnection() = active.checkConnection()

    override fun send(command: RemoteCommand) = active.send(command)

    override fun startHolding(command: RemoteCommand, holdId: Long) = active.startHolding(command, holdId)

    override fun stopHolding(holdId: Long) = active.stopHolding(holdId)

    internal suspend fun sendMicrophoneAudio(
        stop: Deferred<Unit>,
        onListening: () -> Unit,
        onFinishing: () -> Unit,
    ) {
        if (activePlatform.value != TvPlatform.ANDROID_TV) {
            throw IOException("This TV does not support voice through the remote.")
        }
        androidTv.sendMicrophoneAudio(stop, onListening, onFinishing)
    }

    override fun close() {
        controllers.values.forEach(RemoteController::close)
        scope.cancel()
    }

    /**
     * Looks up the identifier a TV keeps when its IP address changes, for TVs saved before it was
     * recorded. Android TV is identified by the certificate pinned at pairing, so it needs none.
     */
    suspend fun identify(device: TvDevice): String? = withContext(Dispatchers.IO) {
        when (device.platform) {
            TvPlatform.ANDROID_TV -> null
            TvPlatform.WEBOS -> WebOsDiscovery.readDeviceId(device.host)
            TvPlatform.SAMSUNG -> SamsungRemoteController.readDeviceInfo(device.host)?.id
            TvPlatform.ROKU -> RokuRemoteController.readDeviceInfo(device.host)?.serial
        }
    }

    /**
     * Probes an address typed into Add by IP. Android TV answers on its pairing port, Samsung
     * and Roku on their control APIs, and webOS on its remote port.
     */
    private suspend fun detectPlatform(host: String): TvPlatform = withContext(Dispatchers.IO) {
        coroutineScope {
            val android = async { isPortOpen(host, TvDevice.PAIRING_PORT) }
            val samsung = async { SamsungRemoteController.readDeviceInfo(host) != null }
            val roku = async { RokuRemoteController.readDeviceInfo(host) != null }
            val webos = async { isPortOpen(host, TvDevice.WEBOS_PORT) }
            when {
                android.await() -> TvPlatform.ANDROID_TV
                samsung.await() -> TvPlatform.SAMSUNG
                roku.await() -> TvPlatform.ROKU
                webos.await() -> TvPlatform.WEBOS
                else -> TvPlatform.ANDROID_TV
            }
        }
    }

    private fun isPortOpen(host: String, port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(host, port), PROBE_TIMEOUT_MS) }
        true
    } catch (_: IOException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

    private companion object {
        const val PROBE_TIMEOUT_MS = 2_500
    }
}
