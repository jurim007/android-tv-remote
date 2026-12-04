package com.jurim007.androidtvremote.data.net

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/** Wakes a TV from standby with Wake-on-LAN magic packets. */
internal object WakeOnLan {
    private val IPV4 = Regex("""\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}""")
    val MAC_ADDRESS = Regex("""[0-9A-Fa-f]{2}([:-][0-9A-Fa-f]{2}){5}""")

    /** Sends packets for each MAC to the broadcast address and the TV's /24 subnet. */
    fun send(host: String, macAddresses: List<String>) {
        val targets = buildList {
            add(InetAddress.getByName("255.255.255.255"))
            IPV4.matchEntire(host)?.let { add(InetAddress.getByName(host.substringBeforeLast('.') + ".255")) }
        }
        DatagramSocket().use { socket ->
            socket.broadcast = true
            macAddresses.forEach { mac ->
                val packet = magicPacket(mac) ?: return@forEach
                repeat(3) {
                    targets.forEach { target ->
                        listOf(7, 9).forEach { port -> socket.send(DatagramPacket(packet, packet.size, target, port)) }
                    }
                }
            }
        }
    }

    fun magicPacket(mac: String): ByteArray? {
        if (!MAC_ADDRESS.matches(mac)) return null
        val address = mac.split(':', '-').map { it.toInt(16).toByte() }
        return ByteArray(6) { 0xFF.toByte() } + List(16) { address }.flatten().toByteArray()
    }

    /** Normalizes a MAC such as `b0-a7-37-96-4d-fb` to `B0:A7:37:96:4D:FB`, or null if invalid. */
    fun normalize(mac: String?): String? = mac?.trim()
        ?.takeIf { MAC_ADDRESS.matches(it) }
        ?.uppercase()?.replace('-', ':')
        ?.takeUnless { it == "00:00:00:00:00:00" }
}
