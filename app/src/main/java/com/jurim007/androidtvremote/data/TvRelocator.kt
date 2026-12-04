package com.jurim007.androidtvremote.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.jurim007.androidtvremote.data.net.PinnedTrustManager
import com.jurim007.androidtvremote.data.net.SsdpDiscovery
import com.jurim007.androidtvremote.data.roku.RokuProtocol
import com.jurim007.androidtvremote.data.roku.RokuRemoteController
import com.jurim007.androidtvremote.data.samsung.SamsungRemoteController
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvPlatform
import com.jurim007.androidtvremote.domain.normalizeDeviceId
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Searches the local network once for TVs of one platform and reports each with its stable
 * identity, so a saved TV that changed IP address can be found again. It runs its own short
 * search and never touches the controllers' discovery or connection state. Everything it opens
 * is closed when the search ends or is cancelled.
 */
internal class TvRelocator(context: Context) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(NsdManager::class.java)

    suspend fun scan(platform: TvPlatform, durationMs: Long = SCAN_MS): List<TvDevice> = withContext(Dispatchers.IO) {
        when (platform) {
            TvPlatform.ANDROID_TV -> scanAndroidTv(durationMs)
            TvPlatform.WEBOS -> ssdp(WEBOS_TARGET, durationMs) { host, headers ->
                TvDevice(name = host, host = host, port = TvDevice.WEBOS_PORT, platform = TvPlatform.WEBOS,
                    deviceId = normalizeDeviceId(headers["USN"]))
            }
            TvPlatform.SAMSUNG -> ssdp(SAMSUNG_TARGET, durationMs) { host, _ ->
                SamsungRemoteController.readDeviceInfo(host)?.let { info ->
                    TvDevice(name = host, host = host, port = TvDevice.SAMSUNG_PORT, platform = TvPlatform.SAMSUNG,
                        deviceId = info.id)
                }
            }
            TvPlatform.ROKU -> ssdp(RokuProtocol.SEARCH_TARGET, durationMs) { host, _ ->
                RokuRemoteController.readDeviceInfo(host)?.let { info ->
                    TvDevice(name = host, host = host, port = TvDevice.ROKU_PORT, platform = TvPlatform.ROKU,
                        deviceId = info.serial)
                }
            }
        }
    }

    private suspend fun ssdp(
        target: String,
        durationMs: Long,
        resolve: (String, Map<String, String>) -> TvDevice?,
    ): List<TvDevice> = coroutineScope {
        val discovery = SsdpDiscovery(appContext, this, target, resolve)
        discovery.start()
        try {
            delay(durationMs)
        } finally {
            discovery.stop()
        }
        discovery.devices.value
    }

    /** mDNS finds Android TVs; a short TLS handshake reads each one's certificate fingerprint. */
    private suspend fun scanAndroidTv(durationMs: Long): List<TvDevice> {
        val manager = nsdManager ?: return emptyList()
        val found = mutableListOf<NsdServiceInfo>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                synchronized(found) { found += serviceInfo }
            }
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        try {
            manager.discoverServices(ANDROID_TV_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Android TV search could not start", error)
            return emptyList()
        }
        try {
            delay(durationMs)
        } finally {
            try {
                manager.stopServiceDiscovery(listener)
            } catch (_: RuntimeException) {
                // Already stopped.
            }
        }
        // Resolve one at a time, as older Android versions require.
        val addresses = synchronized(found) { found.toList() }
            .distinctBy { it.serviceName }
            .mapNotNull { resolve(manager, it) }
            .distinct()
        return coroutineScope {
            addresses.map { (host, port) ->
                async {
                    probeFingerprint(host, port)?.let { fingerprint ->
                        TvDevice(name = host, host = host, port = port, serverCertificateFingerprint = fingerprint)
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(manager: NsdManager, service: NsdServiceInfo): Pair<String, Int>? =
        withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                try {
                    manager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                            if (continuation.isActive) continuation.resume(null)
                        }

                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            val host = resolved.host?.hostAddress
                            if (continuation.isActive) {
                                continuation.resume(host?.takeIf { resolved.port > 0 }?.let { it to resolved.port })
                            }
                        }
                    })
                } catch (error: RuntimeException) {
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        }

    companion object {
        private const val TAG = "TvRelocator"
        const val SCAN_MS = 5_000L
        private const val RESOLVE_TIMEOUT_MS = 2_500L
        private const val PROBE_TIMEOUT_MS = 2_500
        private const val ANDROID_TV_TYPE = "_androidtvremote2._tcp."
        private const val WEBOS_TARGET = "urn:lge-com:service:webos-second-screen:1"
        private const val SAMSUNG_TARGET = "urn:samsung.com:device:RemoteControlReceiver:1"

        /**
         * Reads the certificate an Android TV presents on [port]. The fingerprint is recorded as
         * soon as the TV sends its certificate, even if the handshake then stops; nothing is sent.
         */
        fun probeFingerprint(host: String, port: Int): String? {
            val trustManager = PinnedTrustManager(expectedFingerprint = null)
            return try {
                val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), SecureRandom()) }
                Socket().use { plain ->
                    plain.connect(InetSocketAddress(host, port), PROBE_TIMEOUT_MS)
                    plain.soTimeout = PROBE_TIMEOUT_MS
                    (context.socketFactory.createSocket(plain, host, port, true) as SSLSocket).use { it.startHandshake() }
                }
                trustManager.receivedFingerprint
            } catch (error: Exception) {
                trustManager.receivedFingerprint
            }
        }
    }
}
