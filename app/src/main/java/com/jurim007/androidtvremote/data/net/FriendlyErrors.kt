package com.jurim007.androidtvremote.data.net

import java.io.IOException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/*
 * Plain-language error messages. A message is a short title, a line break, then one or two
 * sentences saying what to do; the app shows the title in bold and the rest below it.
 * Technical details stay in the log.
 */

/** The message for a TV that couldn't be connected to. */
internal fun connectionFailureMessage(deviceName: String, deviceHost: String, error: Throwable): String {
    val title = "Can’t reach $deviceName"
    val detail = when {
        error.isUnreachable() -> differentNetworkHint(deviceHost, error)
            ?: "Make sure the TV is on and connected to the same Wi-Fi as your phone."
        error.causes().any { it is UnknownHostException } ->
            "Your phone doesn’t seem to be on a network. Check your Wi-Fi connection."
        error.causes().any { it is SSLException } ->
            "The TV refused the secure connection. Try pairing it again from the TV menu."
        else -> "Something went wrong while connecting. Try again in a moment."
    }
    return "$title\n$detail"
}

/** The message for an action in the app that failed, such as saving a setting. */
internal fun actionFailureMessage(action: String, error: Throwable): String {
    val detail = when {
        error.isUnreachable() -> "The TV didn’t answer. Make sure it’s on and on the same Wi-Fi as your phone."
        error.causes().any { it is IOException } -> "Check your Wi-Fi connection and try again."
        else -> "Please try again."
    }
    return "$action\n$detail"
}

/**
 * When the error shows the phone's own address and it's on a different subnet from the TV, says
 * so: a phone on a guest network or a second router can't reach the TV.
 */
internal fun differentNetworkHint(tvHost: String, error: Throwable): String? {
    val phone = error.causes()
        .mapNotNull { it.message }
        .firstNotNullOfOrNull { LocalAddressPattern.find(it)?.groupValues?.get(1) }
        ?: return null
    if (!Ipv4Pattern.matches(tvHost) || subnet(phone) == subnet(tvHost)) return null
    return "Your phone ($phone) and the TV ($tvHost) are on different networks. " +
        "Connect your phone to the same Wi-Fi as the TV."
}

private val LocalAddressPattern = Regex("""from /(\d{1,3}(?:\.\d{1,3}){3})""")
private val Ipv4Pattern = Regex("""\d{1,3}(?:\.\d{1,3}){3}""")

private fun subnet(address: String) = address.substringBeforeLast('.')

private fun Throwable.causes(): Sequence<Throwable> = generateSequence(this) { it.cause }
