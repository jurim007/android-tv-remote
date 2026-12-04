package com.jurim007.androidtvremote.data.net

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import com.jurim007.androidtvremote.domain.TvDevice
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Finds TVs that answer an SSDP search for [searchTarget]. [resolve] turns a reply into a TV, or
 * null to skip it; it may make short network requests, such as reading the TV's name.
 */
internal class SsdpDiscovery(
    context: Context,
    private val scope: CoroutineScope,
    private val searchTarget: String,
    private val resolve: (host: String, headers: Map<String, String>) -> TvDevice?,
) {
    private val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)
    private val mutableDevices = MutableStateFlow<List<TvDevice>>(emptyList())
    val devices: StateFlow<List<TvDevice>> = mutableDevices.asStateFlow()

    private val lock = Any()
    private var job: Job? = null
    private var socket: DatagramSocket? = null

    fun start() {
        synchronized(lock) {
            if (job != null) return
            mutableDevices.value = emptyList()
            job = scope.launch { search() }
        }
    }

    fun stop() {
        synchronized(lock) {
            job?.cancel()
            job = null
            socket?.close()
            socket = null
        }
    }

    private suspend fun search() {
        val multicastLock = wifiManager?.createMulticastLock("TVControl discovery")?.apply {
            setReferenceCounted(false)
        }
        val seen = mutableSetOf<String>()
        val found = linkedMapOf<String, TvDevice>()
        try {
            multicastLock?.acquire()
            val datagramSocket = DatagramSocket().apply { soTimeout = RECEIVE_TIMEOUT_MS }
            synchronized(lock) { socket = datagramSocket }
            val query = searchRequest(searchTarget).toByteArray(Charsets.US_ASCII)
            val group = InetAddress.getByName(SSDP_ADDRESS)
            val buffer = ByteArray(2048)
            var nextSearch = 0L
            while (currentCoroutineContext().isActive && synchronized(lock) { socket === datagramSocket }) {
                val now = System.currentTimeMillis()
                if (now >= nextSearch) {
                    datagramSocket.send(DatagramPacket(query, query.size, group, SSDP_PORT))
                    nextSearch = now + SEARCH_INTERVAL_MS
                }
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    datagramSocket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val host = packet.address?.hostAddress ?: continue
                if (!seen.add(host)) continue
                val headers = parseResponse(String(packet.data, 0, packet.length, Charsets.UTF_8), searchTarget)
                    ?: continue
                val device = try {
                    resolve(host, headers)
                } catch (error: IOException) {
                    Log.d(TAG, "Skipped $host: ${error.message}")
                    null
                } ?: continue
                found[host] = device
                mutableDevices.value = found.values.sortedBy(TvDevice::name)
            }
        } catch (error: IOException) {
            if (synchronized(lock) { socket } != null) Log.w(TAG, "Discovery of $searchTarget stopped", error)
        } finally {
            synchronized(lock) {
                socket?.close()
                socket = null
            }
            multicastLock?.takeIf { it.isHeld }?.release()
        }
    }

    companion object {
        private const val TAG = "SsdpDiscovery"
        private const val SSDP_ADDRESS = "239.255.255.250"
        private const val SSDP_PORT = 1900
        private const val SEARCH_INTERVAL_MS = 3_000L
        private const val RECEIVE_TIMEOUT_MS = 1_000

        fun searchRequest(searchTarget: String): String = "M-SEARCH * HTTP/1.1\r\n" +
            "HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n" +
            "MAN: \"ssdp:discover\"\r\n" +
            "MX: 2\r\n" +
            "ST: $searchTarget\r\n\r\n"

        /** Sends a search for [searchTarget] to one [host] and returns its reply, or null. */
        fun queryHost(host: String, searchTarget: String, timeoutMs: Int = 2_000): Map<String, String>? = try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 500
                val query = searchRequest(searchTarget).toByteArray(Charsets.US_ASCII)
                val target = InetAddress.getByName(host)
                val buffer = ByteArray(2048)
                val deadline = System.currentTimeMillis() + timeoutMs
                var nextSend = 0L
                var reply: Map<String, String>? = null
                while (reply == null && System.currentTimeMillis() < deadline) {
                    if (System.currentTimeMillis() >= nextSend) {
                        socket.send(DatagramPacket(query, query.size, target, SSDP_PORT))
                        nextSend = System.currentTimeMillis() + 700
                    }
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(packet)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    if (packet.address != target) continue
                    reply = parseResponse(String(packet.data, 0, packet.length, Charsets.UTF_8), searchTarget)
                }
                reply
            }
        } catch (error: IOException) {
            null
        }

        /** The reply's headers, keyed in upper case, when it answers a search for [searchTarget]. */
        fun parseResponse(response: String, searchTarget: String): Map<String, String>? {
            val lines = response.split("\r\n", "\n")
            if (lines.firstOrNull()?.startsWith("HTTP/1.1 200", ignoreCase = true) != true) return null
            val headers = lines.drop(1).mapNotNull { line ->
                val separator = line.indexOf(':')
                if (separator <= 0) null else line.substring(0, separator).trim().uppercase() to line.substring(separator + 1).trim()
            }.toMap()
            val serviceType = headers["ST"].orEmpty() + " " + headers["USN"].orEmpty()
            return headers.takeIf { serviceType.contains(searchTarget, ignoreCase = true) }
        }
    }
}
