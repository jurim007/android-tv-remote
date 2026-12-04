package com.jurim007.androidtvremote.data.roku

import com.jurim007.androidtvremote.data.net.SimpleXml
import com.jurim007.androidtvremote.data.net.WakeOnLan
import com.jurim007.androidtvremote.domain.RemoteCommand
import com.jurim007.androidtvremote.domain.TvAppCatalog
import com.jurim007.androidtvremote.domain.TvInstalledApp
import com.jurim007.androidtvremote.domain.normalizeDeviceId
import java.net.URLEncoder

/**
 * Roku's External Control Protocol (ECP): plain HTTP on port 8060. Key names and endpoints
 * follow the open-source rokuecp library (0.19.5) and Roku's ECP documentation.
 */
internal object RokuProtocol {
    const val SEARCH_TARGET = "roku:ecp"

    /** Shown when the Roku refuses control because "Control by mobile apps" is turned off. */
    const val CONTROL_DISABLED =
        "The Roku is refusing remote control. On the Roku, open Settings → System → Advanced system settings → " +
            "Control by mobile apps, and turn on network access."

    /** The ECP key for a remote button, or null when the command isn't a single key. */
    fun keyName(command: RemoteCommand): String? = when (command) {
        RemoteCommand.Up -> "Up"
        RemoteCommand.Down -> "Down"
        RemoteCommand.Left -> "Left"
        RemoteCommand.Right -> "Right"
        RemoteCommand.Select -> "Select"
        RemoteCommand.Back -> "Back"
        RemoteCommand.Home -> "Home"
        RemoteCommand.VolumeUp -> "VolumeUp"
        RemoteCommand.VolumeDown -> "VolumeDown"
        RemoteCommand.Mute -> "VolumeMute"
        RemoteCommand.ChannelUp -> "ChannelUp"
        RemoteCommand.ChannelDown -> "ChannelDown"
        RemoteCommand.Delete -> "Backspace"
        else -> null
    }

    fun keypressPath(key: String) = "/keypress/$key"

    fun keyPath(key: String, down: Boolean) = if (down) "/keydown/$key" else "/keyup/$key"

    /** One character of text, sent as a `Lit_` key with the character URL-encoded. */
    fun literalPath(character: String) = "/keypress/Lit_" + encode(character)

    fun launchPath(appId: String) = "/launch/" + encode(appId)

    /** Splits text into characters, keeping emoji and other surrogate pairs whole. */
    fun characters(text: String): List<String> {
        val result = mutableListOf<String>()
        var index = 0
        while (index < text.length) {
            val next = text.offsetByCodePoints(index, 1)
            result += text.substring(index, next)
            index = next
        }
        return result
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    class DeviceInfo(
        val name: String?,
        val isTv: Boolean,
        val macAddresses: List<String>,
        val powerMode: String?,
        /** The serial number, which stays the same when the Roku's IP address changes. */
        val serial: String? = null,
    ) {
        /** Roku TVs report `PowerOn`; standby shows as `Ready`, `DisplayOff` or similar. */
        val isPoweredOn: Boolean
            get() = powerMode == null || powerMode == "PowerOn"
    }

    /** Reads `/query/device-info`, or null when the reply isn't a Roku device-info document. */
    fun parseDeviceInfo(xml: String): DeviceInfo? {
        if (!xml.contains("<device-info")) return null
        val name = listOf("user-device-name", "friendly-device-name", "default-device-name", "model-name")
            .firstNotNullOfOrNull { SimpleXml.text(xml, it) }
        return DeviceInfo(
            name = name,
            isTv = SimpleXml.text(xml, "is-tv") == "true",
            macAddresses = listOf("ethernet-mac", "wifi-mac").mapNotNull { WakeOnLan.normalize(SimpleXml.text(xml, it)) },
            powerMode = SimpleXml.text(xml, "power-mode"),
            serial = normalizeDeviceId(SimpleXml.text(xml, "serial-number")),
        )
    }

    /** Reads `/query/apps`. Roku TVs list their inputs here too, with `tvinput.` IDs. */
    fun parseApps(xml: String): List<TvInstalledApp> = SimpleXml.elements(xml, "app")
        .mapNotNull { (attributes, title) ->
            val id = attributes["id"]?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            TvInstalledApp(id, title.ifBlank { id })
        }
        .distinctBy(TvInstalledApp::id)

    /** The app ID in `/query/active-app`, or null on the home screen. */
    fun parseActiveApp(xml: String): String? =
        SimpleXml.elements(xml, "app").firstNotNullOfOrNull { (attributes, _) -> attributes["id"] }

    /** Input keys tried in order when a Roku TV doesn't list its inputs. */
    val INPUT_KEYS = listOf("InputHDMI1", "InputHDMI2", "InputHDMI3", "InputHDMI4", "InputAV1", "InputTuner")

    /** The inputs among a Roku TV's apps, in a stable order: HDMI ports, then AV, then antenna. */
    fun inputs(apps: List<TvInstalledApp>?): List<TvInstalledApp> = apps.orEmpty()
        .filter { it.id.startsWith(TvAppCatalog.ROKU_INPUT_PREFIX) }
        .sortedWith(compareBy({ inputRank(it.id) }, { it.id }))

    private fun inputRank(id: String): Int = when {
        id.contains("hdmi") -> 0
        id == TvAppCatalog.ROKU_ANTENNA_INPUT -> 2
        else -> 1
    }

    /** The input Source switches to next: the one after [currentId], wrapping around. */
    fun nextInput(inputs: List<TvInstalledApp>, currentId: String?): TvInstalledApp? {
        if (inputs.isEmpty()) return null
        val current = inputs.indexOfFirst { it.id == currentId }
        return inputs[(current + 1) % inputs.size]
    }
}
