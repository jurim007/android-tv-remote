package com.jurim007.androidtvremote.data.net

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LanHttpClientTest {
    private fun response(raw: String) = LanHttpClient.readResponse(raw.byteInputStream(Charsets.ISO_8859_1))

    @Test
    fun readsContentLengthBodies() {
        val reply = response("HTTP/1.1 200 OK\r\nContent-Length: 5\r\nContent-Type: text/xml\r\n\r\nhello trailing")
        assertEquals(200, reply.status)
        assertEquals("hello", reply.text)
    }

    @Test
    fun readsChunkedBodies() {
        val reply = response("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n4\r\nRoku\r\n6;ext=1\r\n rocks\r\n0\r\n\r\n")
        assertEquals("Roku rocks", reply.text)
    }

    @Test
    fun readsBodiesUntilTheConnectionCloses() {
        val reply = response("HTTP/1.0 403 Forbidden\r\nServer: Roku\r\n\r\nECP command not allowed")
        assertEquals(403, reply.status)
        assertFalse(reply.isSuccessful)
        assertEquals("ECP command not allowed", reply.text)
    }

    @Test
    fun onlyLocalAddressesAreAllowed() {
        listOf("192.168.1.20", "10.0.0.5", "172.16.4.1", "127.0.0.1", "169.254.1.2", "fd12::1", "fe80::1")
            .forEach { assertTrue(it, LanHttpClient.isLocalAddress(InetAddress.getByName(it))) }
        listOf("8.8.8.8", "100.64.0.1", "2001:4860::8888")
            .forEach { assertFalse(it, LanHttpClient.isLocalAddress(InetAddress.getByName(it))) }
        assertThrows(IOException::class.java) { LanHttpClient.get("8.8.8.8", 80, "/") }
    }

    @Test
    fun sendsRequestsToALocalServer() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            var requestLine = ""
            val worker = thread {
                server.accept().use { client ->
                    requestLine = client.getInputStream().bufferedReader().readLine()
                    client.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok".toByteArray())
                }
            }
            val reply = LanHttpClient.post("127.0.0.1", server.localPort, "/keypress/Home")
            worker.join()
            assertEquals("POST /keypress/Home HTTP/1.1", requestLine)
            assertEquals("ok", reply.text)
        }
    }
}
