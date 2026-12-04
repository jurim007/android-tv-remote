package com.jurim007.androidtvremote.data.net

import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.PortUnreachableException
import java.net.SocketTimeoutException

/** Nothing answered at the TV's address within the timeout. */
internal class TvUnreachableException(message: String = "The TV did not answer.") : IOException(message)

/**
 * Whether a failed connection means nothing answered at the address (refused, timed out, no
 * route), as when the TV moved to another IP address. Pairing or certificate errors don't count.
 */
internal fun Throwable.isUnreachable(): Boolean = generateSequence(this) { it.cause }.any {
    it is TvUnreachableException || it is ConnectException || it is NoRouteToHostException ||
        it is PortUnreachableException || it is SocketTimeoutException
}
