package com.jurim007.androidtvremote.domain

/** A kind of TV the remote can control. [displayName] is what the TV type badge shows. */
enum class TvPlatform(val displayName: String) {
    ANDROID_TV("Android TV"),
    WEBOS("webOS"),
    SAMSUNG("Samsung"),
    ROKU("Roku"),
}

data class TvDevice(
    val name: String,
    val host: String,
    val port: Int = REMOTE_PORT,
    val serverCertificateFingerprint: String? = null,
    val usesUniqueClientIdentity: Boolean = false,
    val platform: TvPlatform = TvPlatform.ANDROID_TV,
    /** Key or token the TV issued when its connection prompt was accepted (webOS, Samsung). */
    val clientKey: String? = null,
    /** Network adapters of the TV, used to wake it with Wake-on-LAN. */
    val macAddresses: List<String> = emptyList(),
    /** For Android-based TVs: true for Google TV, false for Android TV, null until detected. */
    val isGoogleTv: Boolean? = null,
    /** A streaming player plugged into a TV, such as a Roku stick, which can't control the TV itself. */
    val isStreamingPlayer: Boolean = false,
    /**
     * An identifier the TV keeps when its IP address changes: the webOS UPnP UUID, the Samsung
     * device UDN or the Roku serial number. Android TV uses its certificate fingerprint instead.
     */
    val deviceId: String? = null,
) {
    val id: String
        get() = "$host:$port"

    /** What identifies this TV regardless of its address, or null until it's known. */
    val stableId: String?
        get() = when (platform) {
            TvPlatform.ANDROID_TV -> serverCertificateFingerprint?.uppercase()
            else -> deviceId
        }

    /** What this TV can do; controls it can't do are hidden like the microphone on webOS. */
    val capabilities: Set<TvCapability>
        get() = when {
            isStreamingPlayer -> emptySet()
            platform == TvPlatform.ANDROID_TV -> TvCapability.entries.toSet()
            else -> TvCapability.entries.toSet() - TvCapability.MICROPHONE
        }

    companion object {
        const val REMOTE_PORT = 6466
        const val PAIRING_PORT = 6467
        const val WEBOS_PORT = 3001
        const val SAMSUNG_PORT = 8002
        const val SAMSUNG_REST_PORT = 8001
        const val ROKU_PORT = 8060
    }
}

/** Remote controls that not every TV supports. */
enum class TvCapability { POWER, VOLUME, MUTE, CHANNELS, SOURCE, MICROPHONE }

/** An app the connected TV reports as installed. */
data class TvInstalledApp(val id: String, val title: String)

enum class TvConnectionPhase {
    DISCONNECTED,
    DISCOVERING,
    CONNECTING,
    PAIRING,
    CONNECTED,
    ERROR,
}

data class TvConnectionState(
    val phase: TvConnectionPhase = TvConnectionPhase.DISCONNECTED,
    val device: TvDevice? = null,
    val message: String? = null,
    val supportedFeatures: Int = 0,
    val pairingReady: Boolean = false,
    val needsPairing: Boolean = false,
    /** Apps installed on the connected TV, or null when the TV can't report them. */
    val installedApps: List<TvInstalledApp>? = null,
    /** Set once an Android-based TV shows its home screen, which tells Google TV apart. */
    val detectedGoogleTv: Boolean? = null,
)

/** The label for a TV's type badge, or null while an Android-based TV's type is unknown. */
fun tvTypeLabel(tv: TvDevice?, state: TvConnectionState): String? {
    tv ?: return null
    if (tv.platform != TvPlatform.ANDROID_TV) return tv.platform.displayName
    // Google TV runs on Android TV; it is told apart by its home screen.
    return when (state.detectedGoogleTv.takeIf { state.device?.id == tv.id } ?: tv.isGoogleTv) {
        true -> "Google TV"
        false -> tv.platform.displayName
        null -> null
    }
}

/** Normalizes a TV's identifier so the same TV always compares equal, e.g. "uuid:AB-12" → "ab-12". */
fun normalizeDeviceId(raw: String?): String? =
    raw?.trim()?.removePrefix("uuid:")?.removePrefix("UUID:")?.substringBefore("::")?.trim()?.lowercase()?.takeIf(String::isNotEmpty)
