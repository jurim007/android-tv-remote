package com.jurim007.androidtvremote.data.net

import java.io.IOException
import java.net.ServerSocket
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TvUnreachableTest {
    @Test
    fun aRefusedConnectionCountsAsUnreachable() {
        // Take a free port, then close it so nothing answers there.
        val port = ServerSocket(0).use { it.localPort }
        try {
            LanHttpClient.get("127.0.0.1", port, "/")
            fail("Nothing should answer on port $port")
        } catch (error: IOException) {
            assertTrue(error.isUnreachable())
        }
    }

    @Test
    fun onlyAddressFailuresCountAsUnreachable() {
        assertTrue(TvUnreachableException().isUnreachable())
        assertTrue(IOException("wrapped", SocketTimeoutException()).isUnreachable())
        // A TV that answers but rejects the connection is not a TV that moved.
        assertFalse(SSLHandshakeException("certificate changed").isUnreachable())
        assertFalse(IOException("The TV closed the connection.").isUnreachable())
    }
}
