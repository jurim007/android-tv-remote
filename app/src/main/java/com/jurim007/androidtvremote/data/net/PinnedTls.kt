package com.jurim007.androidtvremote.data.net

import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import okhttp3.OkHttpClient

internal class CertificateChangedException :
    CertificateException("The TV certificate changed after pairing.")

/**
 * Accepts a TV's self-signed certificate on first contact, records its fingerprint, and
 * requires the same certificate on later connections.
 */
internal class PinnedTrustManager(private val expectedFingerprint: String?) : X509TrustManager {
    @Volatile
    var receivedFingerprint: String? = null
        private set

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val certificate = chain?.firstOrNull() ?: throw CertificateException("The TV did not provide a certificate.")
        val fingerprint = fingerprint(certificate)
        if (expectedFingerprint != null && !fingerprint.equals(expectedFingerprint, ignoreCase = true)) {
            throw CertificateChangedException()
        }
        receivedFingerprint = fingerprint
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    companion object {
        fun fingerprint(certificate: X509Certificate): String =
            MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
                .joinToString(":") { "%02X".format(it) }
    }
}

/** An HTTP client that trusts only the TV certificate [trustManager] pins. */
internal fun pinnedHttpClient(base: OkHttpClient, trustManager: PinnedTrustManager): OkHttpClient {
    val sslContext = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), SecureRandom()) }
    return base.newBuilder()
        .sslSocketFactory(sslContext.socketFactory, trustManager)
        // TV certificates name the manufacturer, not the TV's address; the fingerprint pins it instead.
        .hostnameVerifier { _, _ -> true }
        .build()
}
