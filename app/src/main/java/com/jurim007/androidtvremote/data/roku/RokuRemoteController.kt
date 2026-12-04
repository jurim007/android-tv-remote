package com.jurim007.androidtvremote.data.roku

import android.content.Context
import com.jurim007.androidtvremote.data.net.LanHttpClient
import com.jurim007.androidtvremote.data.net.LanHttpResponse
import com.jurim007.androidtvremote.data.net.LanRemoteController
import com.jurim007.androidtvremote.data.net.SsdpDiscovery
import com.jurim007.androidtvremote.data.net.TvCommandException
import com.jurim007.androidtvremote.data.protocol.TvRemoteProtocol
import com.jurim007.androidtvremote.domain.RemoteCommand
import com.jurim007.androidtvremote.domain.TvAppCatalog
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvInstalledApp
import com.jurim007.androidtvremote.domain.TvPlatform
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.flow.StateFlow

/**
 * Controls Roku TVs and streaming players over ECP. There's no pairing: the Roku accepts commands
 * from the local network unless "Control by mobile apps" is turned off.
 */
internal class RokuRemoteController(context: Context) : LanRemoteController<RokuRemoteController.RokuSession>() {
    override val tag = "RokuRemote"

    private val discovery = SsdpDiscovery(context, scope, RokuProtocol.SEARCH_TARGET) { host, headers ->
        val location = headers["LOCATION"]?.let { runCatching { URI(it) }.getOrNull() }
        val address = location?.host ?: host
        val info = readDeviceInfo(address) ?: return@SsdpDiscovery null
        info.toDevice(address)
    }
    override val discoveredDevices: StateFlow<List<TvDevice>> = discovery.devices

    /** Source keys used on Roku TVs that don't list their inputs, cycled in order. */
    @Volatile
    private var nextInputKey = 0

    override fun startDiscovery() {
        discovery.start()
        setDiscovering(true)
    }

    override fun stopDiscovery() {
        discovery.stop()
        setDiscovering(false)
    }

    override fun supportedFeatures(device: TvDevice): Int =
        if (device.isStreamingPlayer) STREAMING_PLAYER_FEATURES else TV_FEATURES

    override suspend fun pair(device: TvDevice, onPrompt: () -> Unit): TvDevice {
        val info = requestDeviceInfo(device.host)
        return device.copy(
            name = info.name ?: device.name,
            port = TvDevice.ROKU_PORT,
            platform = TvPlatform.ROKU,
            isStreamingPlayer = !info.isTv,
            macAddresses = info.macAddresses.ifEmpty { device.macAddresses },
            deviceId = info.serial ?: device.deviceId,
        )
    }

    override fun cancelPairingConnection() = Unit

    override suspend fun openSession(device: TvDevice, onClosed: (RokuSession, Throwable) -> Unit): RokuSession {
        requestDeviceInfo(device.host)
        val apps = try {
            RokuProtocol.parseApps(checked(LanHttpClient.get(device.host, device.port, "/query/apps")).text)
        } catch (error: TvCommandException) {
            throw error
        } catch (error: IOException) {
            null
        }
        return RokuSession(device, apps)
    }

    override suspend fun isAlive(session: RokuSession): Boolean =
        LanHttpClient.get(session.device.host, session.device.port, "/query/device-info", timeoutMs = 2_000).isSuccessful

    override suspend fun afterWake(session: RokuSession) {
        if (!requestDeviceInfo(session.device.host).isPoweredOn) press(session, "PowerOn")
    }

    override fun describeFailure(device: TvDevice, error: Throwable): String =
        if (error is TvCommandException) error.message.orEmpty() else super.describeFailure(device, error)

    override fun canHold(command: RemoteCommand): Boolean =
        RokuProtocol.keyName(command) != null && command != RemoteCommand.Delete

    override suspend fun performHold(session: RokuSession, command: RemoteCommand, down: Boolean): Boolean {
        val key = RokuProtocol.keyName(command) ?: return false
        post(session, RokuProtocol.keyPath(key, down))
        return true
    }

    override suspend fun perform(session: RokuSession, command: RemoteCommand) {
        when (command) {
            RemoteCommand.Power -> togglePower(session)
            RemoteCommand.Source -> switchInput(session)
            is RemoteCommand.SendText -> typeText(session, command.text)
            is RemoteCommand.Enter -> {
                typeText(session, command.text)
                press(session, "Enter")
            }
            is RemoteCommand.LaunchApp -> launch(session, command.packageName)
            else -> {
                val key = RokuProtocol.keyName(command) ?: throw TvCommandException("This Roku does not support that remote command.")
                press(session, key)
            }
        }
    }

    /** Roku TVs in standby usually still answer, so Power checks which way to switch. */
    private fun togglePower(session: RokuSession) {
        if (requestDeviceInfo(session.device.host).isPoweredOn) {
            press(session, "PowerOff")
            notePowerOff()
        } else {
            press(session, "PowerOn")
        }
    }

    /** Roku's control API can't open an input list, so Source moves to the next input. */
    private fun switchInput(session: RokuSession) {
        val inputs = RokuProtocol.inputs(session.installedApps)
        if (inputs.isEmpty()) {
            val key = RokuProtocol.INPUT_KEYS[nextInputKey % RokuProtocol.INPUT_KEYS.size]
            nextInputKey += 1
            press(session, key)
            return
        }
        val active = try {
            RokuProtocol.parseActiveApp(checked(LanHttpClient.get(session.device.host, session.device.port, "/query/active-app")).text)
        } catch (error: TvCommandException) {
            throw error
        } catch (error: IOException) {
            null
        }
        val next = RokuProtocol.nextInput(inputs, active) ?: return
        post(session, RokuProtocol.launchPath(next.id))
    }

    private fun typeText(session: RokuSession, text: String) {
        RokuProtocol.characters(text).forEach { post(session, RokuProtocol.literalPath(it)) }
    }

    private fun launch(session: RokuSession, shortcutId: String) {
        val appId = TvAppCatalog.resolveId(TvPlatform.ROKU, shortcutId, session.installedApps)
        val response = LanHttpClient.post(session.device.host, session.device.port, RokuProtocol.launchPath(appId))
        when {
            response.status == HTTP_FORBIDDEN -> throw TvCommandException(RokuProtocol.CONTROL_DISABLED)
            !response.isSuccessful -> throw TvCommandException("That app isn’t installed on ${session.device.name}.")
        }
    }

    private fun press(session: RokuSession, key: String) = post(session, RokuProtocol.keypressPath(key))

    private fun post(session: RokuSession, path: String) {
        checked(LanHttpClient.post(session.device.host, session.device.port, path))
    }

    private fun requestDeviceInfo(host: String): RokuProtocol.DeviceInfo =
        RokuProtocol.parseDeviceInfo(checked(LanHttpClient.get(host, TvDevice.ROKU_PORT, "/query/device-info")).text)
            ?: throw IOException("This doesn’t look like a Roku.")

    internal class RokuSession(
        override val device: TvDevice,
        override val installedApps: List<TvInstalledApp>?,
    ) : Session {
        override fun close() = Unit
    }

    internal companion object {
        private const val HTTP_FORBIDDEN = 403

        const val TV_FEATURES =
            TvRemoteProtocol.FEATURE_KEY or
                TvRemoteProtocol.FEATURE_IME or
                TvRemoteProtocol.FEATURE_POWER or
                TvRemoteProtocol.FEATURE_VOLUME or
                TvRemoteProtocol.FEATURE_APP_LINK

        /** Streaming sticks and boxes can't switch the TV on or change its volume. */
        const val STREAMING_PLAYER_FEATURES =
            TvRemoteProtocol.FEATURE_KEY or
                TvRemoteProtocol.FEATURE_IME or
                TvRemoteProtocol.FEATURE_APP_LINK

        /** A refused request means "Control by mobile apps" is off; anything else is a failure. */
        fun checked(response: LanHttpResponse): LanHttpResponse = when {
            response.status == HTTP_FORBIDDEN -> throw TvCommandException(RokuProtocol.CONTROL_DISABLED)
            !response.isSuccessful -> throw TvCommandException("The Roku couldn’t handle that request (HTTP ${response.status}).")
            else -> response
        }

        /** Reads `/query/device-info`; null when the address isn't a Roku. */
        fun readDeviceInfo(host: String): RokuProtocol.DeviceInfo? = try {
            val response = LanHttpClient.get(host, TvDevice.ROKU_PORT, "/query/device-info", timeoutMs = 3_000)
            if (response.isSuccessful || response.status == HTTP_FORBIDDEN) {
                RokuProtocol.parseDeviceInfo(response.text) ?: if (response.status == HTTP_FORBIDDEN) {
                    RokuProtocol.DeviceInfo(name = null, isTv = true, macAddresses = emptyList(), powerMode = null)
                } else {
                    null
                }
            } else {
                null
            }
        } catch (error: IOException) {
            null
        }

        private fun RokuProtocol.DeviceInfo.toDevice(host: String) = TvDevice(
            name = name ?: "Roku",
            host = host,
            port = TvDevice.ROKU_PORT,
            platform = TvPlatform.ROKU,
            isStreamingPlayer = !isTv,
            macAddresses = macAddresses,
            deviceId = serial,
        )
    }
}
