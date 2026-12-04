package com.jurim007.androidtvremote.data.webos

import android.content.Context
import android.util.Log
import com.jurim007.androidtvremote.data.net.LanHttpClient
import com.jurim007.androidtvremote.data.net.SimpleXml
import com.jurim007.androidtvremote.data.net.SsdpDiscovery
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvPlatform
import com.jurim007.androidtvremote.domain.normalizeDeviceId
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/** Finds webOS TVs on the local network with SSDP, the discovery LG's own remote app uses. */
internal class WebOsDiscovery(context: Context, scope: CoroutineScope) {
    private val ssdp = SsdpDiscovery(context, scope, SERVICE_TYPE) { host, headers ->
        val name = headers["LOCATION"]?.takeIf { it.startsWith("http://", ignoreCase = true) }?.let(::readFriendlyName)
        TvDevice(
            name = name ?: DEFAULT_NAME,
            host = host,
            port = TvDevice.WEBOS_PORT,
            platform = TvPlatform.WEBOS,
            deviceId = normalizeDeviceId(headers["USN"]),
        )
    }
    val devices: StateFlow<List<TvDevice>> = ssdp.devices

    fun start() = ssdp.start()

    fun stop() = ssdp.stop()

    /** Reads the TV's display name from its UPnP description. */
    private fun readFriendlyName(location: String): String? = try {
        val uri = URI(location)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 80
        val path = uri.rawPath?.ifEmpty { "/" } ?: "/"
        SimpleXml.text(LanHttpClient.get(host, port, path, timeoutMs = DESCRIPTION_TIMEOUT_MS).text, "friendlyName")
    } catch (error: IOException) {
        Log.d(TAG, "Could not read the webOS TV name", error)
        null
    } catch (error: IllegalArgumentException) {
        null
    }

    internal data class SearchResponse(val location: String?)

    companion object {
        private const val TAG = "WebOsDiscovery"
        private const val SERVICE_TYPE = "urn:lge-com:service:webos-second-screen:1"
        private const val DESCRIPTION_TIMEOUT_MS = 2_000
        private const val DEFAULT_NAME = "LG webOS TV"

        /**
         * Asks one TV directly for its UPnP UUID, which stays the same when its IP address
         * changes. Used for TVs added by IP, which discovery never saw.
         */
        fun readDeviceId(host: String): String? =
            SsdpDiscovery.queryHost(host, SERVICE_TYPE)?.get("USN")?.let(::normalizeDeviceId)

        /** Returns the response when it comes from a webOS second-screen service. */
        internal fun parseSearchResponse(response: String): SearchResponse? =
            SsdpDiscovery.parseResponse(response, SERVICE_TYPE)?.let { headers ->
                SearchResponse(headers["LOCATION"]?.takeIf { it.startsWith("http://", ignoreCase = true) })
            }
    }
}
