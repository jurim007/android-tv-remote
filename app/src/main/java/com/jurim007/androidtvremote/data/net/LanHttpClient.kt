package com.jurim007.androidtvremote.data.net

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** A TV refused a request with this HTTP status. */
internal class LanHttpException(val status: Int, message: String) : IOException(message)

internal class LanHttpResponse(val status: Int, val body: ByteArray) {
    val text: String
        get() = body.toString(Charsets.UTF_8)

    val isSuccessful: Boolean
        get() = status in 200..299
}

/**
 * Plain HTTP for TV control APIs that have no HTTPS, such as Roku ECP and Samsung's setup API.
 *
 * The app keeps unencrypted traffic blocked everywhere else, and Android can't allow it for local
 * addresses only, so this client talks HTTP itself and refuses any address outside the local
 * network.
 */
internal object LanHttpClient {
    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 6_000
    private const val MAX_BODY_BYTES = 2 * 1024 * 1024

    fun get(host: String, port: Int, path: String, timeoutMs: Int = READ_TIMEOUT_MS): LanHttpResponse =
        request("GET", host, port, path, timeoutMs)

    fun post(host: String, port: Int, path: String, timeoutMs: Int = READ_TIMEOUT_MS): LanHttpResponse =
        request("POST", host, port, path, timeoutMs)

    fun request(method: String, host: String, port: Int, path: String, timeoutMs: Int = READ_TIMEOUT_MS): LanHttpResponse {
        val address = InetAddress.getByName(host)
        if (!isLocalAddress(address)) throw IOException("TVControl only connects to TVs on your local network.")
        Socket().use { socket ->
            socket.soTimeout = timeoutMs
            socket.connect(InetSocketAddress(address, port), minOf(CONNECT_TIMEOUT_MS, timeoutMs))
            val hostHeader = if (address is Inet6Address) "[${address.hostAddress}]:$port" else "${address.hostAddress}:$port"
            val request = "$method $path HTTP/1.1\r\n" +
                "Host: $hostHeader\r\n" +
                "User-Agent: TVControl\r\n" +
                "Accept: */*\r\n" +
                "Content-Length: 0\r\n" +
                "Connection: close\r\n\r\n"
            socket.getOutputStream().apply {
                write(request.toByteArray(Charsets.US_ASCII))
                flush()
            }
            return readResponse(socket.getInputStream())
        }
    }

    /** Private, link-local and loopback addresses, including IPv6 unique-local ones. */
    fun isLocalAddress(address: InetAddress): Boolean = when {
        address.isLoopbackAddress || address.isLinkLocalAddress || address.isSiteLocalAddress -> true
        address is Inet6Address -> (address.address[0].toInt() and 0xFE) == 0xFC
        else -> false
    }

    internal fun readResponse(input: InputStream): LanHttpResponse {
        val statusLine = readLine(input) ?: throw IOException("The TV closed the connection.")
        val status = statusLine.split(' ').getOrNull(1)?.toIntOrNull()
            ?: throw IOException("The TV sent an invalid HTTP response.")
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val separator = line.indexOf(':')
            if (separator > 0) headers[line.substring(0, separator).trim().lowercase()] = line.substring(separator + 1).trim()
        }
        val body = when {
            headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true -> readChunked(input)
            headers["content-length"] != null -> readExactly(input, headers.getValue("content-length").toInt())
            else -> readToEnd(input)
        }
        return LanHttpResponse(status, body)
    }

    private fun readLine(input: InputStream): String? {
        val line = ByteArrayOutputStream()
        while (true) {
            val byte = input.read()
            if (byte < 0) return if (line.size() == 0) null else line.toString(Charsets.ISO_8859_1.name())
            if (byte == '\n'.code) return line.toString(Charsets.ISO_8859_1.name()).trimEnd('\r')
            line.write(byte)
            if (line.size() > 16 * 1024) throw IOException("The TV sent an oversized header.")
        }
    }

    private fun readExactly(input: InputStream, length: Int): ByteArray {
        if (length < 0 || length > MAX_BODY_BYTES) throw IOException("The TV sent an oversized response.")
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val count = input.read(body, read, length - read)
            if (count < 0) throw IOException("The TV ended the response early.")
            read += count
        }
        return body
    }

    private fun readChunked(input: InputStream): ByteArray {
        val body = ByteArrayOutputStream()
        while (true) {
            val size = readLine(input)?.substringBefore(';')?.trim()?.toIntOrNull(16)
                ?: throw IOException("The TV sent an invalid chunk.")
            if (size == 0) {
                while (readLine(input)?.isNotEmpty() == true) Unit
                return body.toByteArray()
            }
            if (body.size() + size > MAX_BODY_BYTES) throw IOException("The TV sent an oversized response.")
            body.write(readExactly(input, size))
            readLine(input)
        }
    }

    private fun readToEnd(input: InputStream): ByteArray {
        val body = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return body.toByteArray()
            if (body.size() + count > MAX_BODY_BYTES) throw IOException("The TV sent an oversized response.")
            body.write(buffer, 0, count)
        }
    }
}
