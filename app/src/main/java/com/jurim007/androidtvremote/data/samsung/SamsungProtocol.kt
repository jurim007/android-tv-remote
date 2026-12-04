package com.jurim007.androidtvremote.data.samsung

import com.jurim007.androidtvremote.data.net.WakeOnLan
import com.jurim007.androidtvremote.domain.RemoteCommand
import com.jurim007.androidtvremote.domain.TvInstalledApp
import com.jurim007.androidtvremote.domain.normalizeDeviceId
import java.util.Base64
import okhttp3.HttpUrl
import org.json.JSONObject

/**
 * Samsung Tizen's remote control API, as implemented by the open-source samsungtvws library
 * (3.0.7): a WebSocket on port 8002 to the `samsung.remote.control` channel, keys sent as
 * `ms.remote.control` messages, and a REST API under `/api/v2/` on port 8001.
 */
internal object SamsungProtocol {
    const val CHANNEL = "samsung.remote.control"
    const val REMOTE_NAME = "TVControl"

    const val EVENT_CONNECT = "ms.channel.connect"
    const val EVENT_UNAUTHORIZED = "ms.channel.unauthorized"
    const val EVENT_TIMEOUT = "ms.channel.timeOut"
    const val EVENT_ERROR = "ms.error"
    const val EVENT_INSTALLED_APPS = "ed.installedApp.get"
    const val EVENT_IME_START = "ms.remote.imeStart"
    const val EVENT_IME_END = "ms.remote.imeEnd"

    /** The control channel's URL; the app name is sent base64-encoded, as the TV expects. */
    fun channelUrl(host: String, port: Int, token: String?): HttpUrl = HttpUrl.Builder()
        // OkHttp opens WebSockets from https URLs; this becomes wss://.
        .scheme("https")
        .host(host)
        .port(port)
        .addPathSegments("api/v2/channels/$CHANNEL")
        .addQueryParameter("name", base64(REMOTE_NAME))
        .apply { if (!token.isNullOrBlank()) addQueryParameter("token", token) }
        .build()

    /** The Samsung key name for a remote button, or null when the command isn't a key. */
    fun keyName(command: RemoteCommand): String? = when (command) {
        RemoteCommand.Up -> "KEY_UP"
        RemoteCommand.Down -> "KEY_DOWN"
        RemoteCommand.Left -> "KEY_LEFT"
        RemoteCommand.Right -> "KEY_RIGHT"
        RemoteCommand.Select -> "KEY_ENTER"
        RemoteCommand.Back -> "KEY_RETURN"
        RemoteCommand.Home -> "KEY_HOME"
        RemoteCommand.VolumeUp -> "KEY_VOLUP"
        RemoteCommand.VolumeDown -> "KEY_VOLDOWN"
        RemoteCommand.Mute -> "KEY_MUTE"
        RemoteCommand.ChannelUp -> "KEY_CHUP"
        RemoteCommand.ChannelDown -> "KEY_CHDOWN"
        RemoteCommand.Source -> "KEY_SOURCE"
        RemoteCommand.Power -> "KEY_POWER"
        else -> null
    }

    enum class KeyAction(val wireName: String) { CLICK("Click"), PRESS("Press"), RELEASE("Release") }

    fun key(key: String, action: KeyAction = KeyAction.CLICK): JSONObject = remoteControl(
        JSONObject()
            .put("Cmd", action.wireName)
            .put("DataOfCmd", key)
            .put("Option", "false")
            .put("TypeOfRemote", "SendRemoteKey"),
    )

    /** Some TVs need this broadcast before they accept the first text. */
    fun textReceived(): JSONObject = channelEmit(
        JSONObject().put("event", "custom.remote.textReceived").put("to", "broadcast"),
    )

    fun inputString(text: String): JSONObject = remoteControl(
        JSONObject()
            .put("Cmd", base64(text))
            .put("DataOfCmd", "base64")
            .put("TypeOfRemote", "SendInputString"),
    )

    /** Finishes text input, like pressing Done on the TV's keyboard. */
    fun inputEnd(): JSONObject = remoteControl(JSONObject().put("TypeOfRemote", "SendInputEnd"))

    fun installedAppsRequest(): JSONObject = channelEmit(
        JSONObject().put("event", EVENT_INSTALLED_APPS).put("to", "host"),
    )

    /** Launches an app over the WebSocket; type 2 apps are web apps opened as deep links. */
    fun launchApp(appId: String, appType: Int?): JSONObject = channelEmit(
        JSONObject()
            .put("event", "ed.apps.launch")
            .put("to", "host")
            .put(
                "data",
                JSONObject()
                    .put("action_type", if (appType == null || appType == 2) "DEEP_LINK" else "NATIVE_LAUNCH")
                    .put("appId", appId)
                    .put("metaTag", ""),
            ),
    )

    /** The token in an `ms.channel.connect` event, or null when the TV doesn't use tokens. */
    fun connectToken(event: JSONObject): String? =
        event.optJSONObject("data")?.optString("token")?.takeIf(String::isNotBlank)

    class InstalledApps(val apps: List<TvInstalledApp>, val types: Map<String, Int>)

    fun parseInstalledApps(event: JSONObject): InstalledApps? {
        val list = event.optJSONObject("data")?.optJSONArray("data") ?: return null
        val apps = mutableListOf<TvInstalledApp>()
        val types = mutableMapOf<String, Int>()
        for (index in 0 until list.length()) {
            val app = list.optJSONObject(index) ?: continue
            val id = app.optString("appId").takeIf(String::isNotBlank) ?: continue
            apps += TvInstalledApp(id, app.optString("name").ifBlank { id })
            if (app.has("app_type")) types[id] = app.optInt("app_type")
        }
        return InstalledApps(apps.distinctBy(TvInstalledApp::id), types)
    }

    class DeviceInfo(
        val name: String?,
        val macAddresses: List<String>,
        val model: String?,
        /** The device UDN, which stays the same when the TV's IP address changes. */
        val id: String? = null,
    )

    /** Reads `GET /api/v2/`, which Tizen TVs answer with a `device` object. */
    fun parseDeviceInfo(body: String): DeviceInfo? {
        val json = try {
            JSONObject(body)
        } catch (_: org.json.JSONException) {
            return null
        }
        val device = json.optJSONObject("device") ?: return null
        val name = device.optString("name").ifBlank { json.optString("name") }.trim().takeIf(String::isNotEmpty)
        return DeviceInfo(
            name = name,
            macAddresses = listOfNotNull(WakeOnLan.normalize(device.optString("wifiMac"))),
            model = device.optString("modelName").takeIf(String::isNotBlank),
            // Home Assistant identifies Samsung TVs the same way: device.udn, else the top-level id.
            id = normalizeDeviceId(device.optString("udn").ifBlank { json.optString("id") }),
        )
    }

    private fun remoteControl(params: JSONObject) = JSONObject().put("method", "ms.remote.control").put("params", params)

    private fun channelEmit(params: JSONObject) = JSONObject().put("method", "ms.channel.emit").put("params", params)

    private fun base64(text: String): String = Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))
}
