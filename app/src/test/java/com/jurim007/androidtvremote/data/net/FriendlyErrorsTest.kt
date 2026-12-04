package com.jurim007.androidtvremote.data.net

import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendlyErrorsTest {
    private val timeout = SocketTimeoutException(
        "failed to connect to /192.168.0.101 (port 6466) from /192.168.1.5 (port 42040) after 6000ms",
    )

    @Test
    fun aTimeoutFromAnotherSubnetSaysTheNetworksDiffer() {
        val message = connectionFailureMessage("Android TV", "192.168.0.101", timeout)
        assertEquals("Can’t reach Android TV", message.substringBefore('\n'))
        assertTrue(message, "different networks" in message)
        assertTrue(message, "192.168.1.5" in message)
        assertFalse("technical text stays in the log", "port 6466" in message)
    }

    @Test
    fun aTimeoutOnTheSameSubnetAsksToCheckTheTv() {
        val message = connectionFailureMessage("Android TV", "192.168.1.20", timeout)
        assertEquals(
            "Can’t reach Android TV\nMake sure the TV is on and connected to the same Wi-Fi as your phone.",
            message,
        )
    }

    @Test
    fun otherErrorsGetAGenericHint() {
        val message = connectionFailureMessage("TCL", "10.0.0.3", IllegalStateException("bad frame 0x1f"))
        assertFalse("bad frame" in message)
        assertTrue(message.startsWith("Can’t reach TCL\n"))
    }

    @Test
    fun actionFailuresKeepTheActionAsTitle() {
        val message = actionFailureMessage("Could not rename the TV", IllegalStateException("disk"))
        assertEquals("Could not rename the TV\nPlease try again.", message)
    }
}
