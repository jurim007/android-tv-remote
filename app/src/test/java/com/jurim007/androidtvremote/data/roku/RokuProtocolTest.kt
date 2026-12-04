package com.jurim007.androidtvremote.data.roku

import com.jurim007.androidtvremote.data.AppShortcutPreferences
import com.jurim007.androidtvremote.data.net.LanHttpResponse
import com.jurim007.androidtvremote.data.net.SsdpDiscovery
import com.jurim007.androidtvremote.data.net.TvCommandException
import com.jurim007.androidtvremote.domain.RemoteCommand
import com.jurim007.androidtvremote.domain.TvAppCatalog
import com.jurim007.androidtvremote.domain.TvAppShortcut
import com.jurim007.androidtvremote.domain.TvCapability
import com.jurim007.androidtvremote.domain.TvConnectionState
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvInstalledApp
import com.jurim007.androidtvremote.domain.TvPlatform
import com.jurim007.androidtvremote.domain.tvTypeLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixtures in src/test/resources/roku were captured from real Rokus by the rokuecp project. */
class RokuProtocolTest {
    private fun fixture(name: String) = javaClass.getResource("/roku/$name")!!.readText()

    @Test
    fun rokuTvsAreRecognizedFromDeviceInfo() {
        val tv = RokuProtocol.parseDeviceInfo(fixture("device-info-7820x.xml"))!!
        assertEquals("58\" Onn Roku TV", tv.name)
        assertTrue(tv.isTv)
        assertTrue(tv.isPoweredOn)
        assertEquals(listOf("D4:3A:2E:07:FD:CB", "D8:13:99:F8:B0:C6"), tv.macAddresses)
    }

    @Test
    fun streamingPlayersAreNotTvs() {
        val player = RokuProtocol.parseDeviceInfo(fixture("device-info.xml"))!!
        assertEquals("My Roku 3", player.name)
        assertFalse(player.isTv)
        assertFalse(RokuProtocol.parseDeviceInfo(fixture("device-info-standby.xml"))!!.isPoweredOn)
        assertNull(RokuProtocol.parseDeviceInfo("<root><device/></root>"))
    }

    @Test
    fun appsIncludeTheTvsInputs() {
        val apps = RokuProtocol.parseApps(fixture("apps-tv.xml"))
        assertTrue(TvInstalledApp("12", "Netflix") in apps)
        assertTrue(TvInstalledApp("tvinput.hdmi1", "Blu-ray player") in apps)
        assertEquals(
            listOf("tvinput.hdmi1", "tvinput.hdmi2", "tvinput.dtv"),
            RokuProtocol.inputs(apps).map { it.id },
        )
        assertEquals("tvinput.dtv", RokuProtocol.parseActiveApp(fixture("active-app-tvinput-dtv.xml")))
        assertNull(RokuProtocol.parseActiveApp("<active-app><app>Roku</app></active-app>"))
    }

    @Test
    fun sourceCyclesThroughTheInputs() {
        val inputs = RokuProtocol.inputs(RokuProtocol.parseApps(fixture("apps-tv.xml")))
        assertEquals("tvinput.hdmi2", RokuProtocol.nextInput(inputs, "tvinput.hdmi1")?.id)
        assertEquals("tvinput.hdmi1", RokuProtocol.nextInput(inputs, "tvinput.dtv")?.id)
        assertEquals("tvinput.hdmi1", RokuProtocol.nextInput(inputs, "12")?.id)
        assertNull(RokuProtocol.nextInput(emptyList(), null))
    }

    @Test
    fun textIsSentOneCharacterAtATime() {
        assertEquals(listOf("h", "é", " ", "😀", "/"), RokuProtocol.characters("hé 😀/"))
        assertEquals("/keypress/Lit_a", RokuProtocol.literalPath("a"))
        assertEquals("/keypress/Lit_%20", RokuProtocol.literalPath(" "))
        assertEquals("/keypress/Lit_%C3%A9", RokuProtocol.literalPath("é"))
        assertEquals("/keypress/Lit_%2F", RokuProtocol.literalPath("/"))
        assertEquals("/launch/tvinput.hdmi1", RokuProtocol.launchPath("tvinput.hdmi1"))
    }

    @Test
    fun remoteButtonsMapToEcpKeys() {
        assertEquals("Select", RokuProtocol.keyName(RemoteCommand.Select))
        assertEquals("VolumeMute", RokuProtocol.keyName(RemoteCommand.Mute))
        assertEquals("Backspace", RokuProtocol.keyName(RemoteCommand.Delete))
        assertEquals("/keydown/Up", RokuProtocol.keyPath("Up", down = true))
        assertEquals("/keyup/Up", RokuProtocol.keyPath("Up", down = false))
        assertNull(RokuProtocol.keyName(RemoteCommand.Power))
    }

    @Test
    fun refusedRequestsExplainControlByMobileApps() {
        val error = assertThrows(TvCommandException::class.java) {
            RokuRemoteController.checked(LanHttpResponse(403, "ECP command not allowed".toByteArray()))
        }
        assertTrue(error.message!!.contains("Control by mobile apps"))
        assertEquals(200, RokuRemoteController.checked(LanHttpResponse(200, ByteArray(0))).status)
    }

    @Test
    fun ssdpRepliesFromRokusAreRecognized() {
        val reply = "HTTP/1.1 200 OK\r\nCache-Control: max-age=3600\r\nST: roku:ecp\r\n" +
            "Location: http://192.168.1.30:8060/\r\nUSN: uuid:roku:ecp:YN00H5555555\r\n\r\n"
        assertEquals("http://192.168.1.30:8060/", SsdpDiscovery.parseResponse(reply, "roku:ecp")?.get("LOCATION"))
    }

    @Test
    fun rokuShortcutsUseVerifiedIdsAndTheTvsApps() {
        val apps = RokuProtocol.parseApps(fixture("apps-tv.xml"))
        assertEquals(
            listOf(TvAppShortcut("Netflix", "12"), TvAppShortcut("Prime Video", "13")),
            TvAppCatalog.defaultShortcuts(TvPlatform.ROKU, apps),
        )
        assertEquals(
            TvAppShortcut("Netflix", "12"),
            TvAppCatalog.translate(TvAppShortcut("Netflix", "com.netflix.ninja"), TvPlatform.ROKU),
        )
        assertEquals("13", TvAppCatalog.resolveId(TvPlatform.ROKU, "amazon", apps))
        // Renamed inputs still get the input logos, matched by ID.
        assertEquals("input.svg", TvAppCatalog.match("tvinput.hdmi1", "Blu-ray player")?.iconAsset)
        assertEquals("livetv.svg", TvAppCatalog.match("tvinput.dtv", "Antenna TV")?.iconAsset)
        assertEquals("roku.svg", TvAppCatalog.match("999999", "The Roku Channel")?.iconAsset)
    }

    @Test
    fun streamingPlayersHideTvControls() {
        val tv = TvDevice("Roku TV", "192.168.1.30", TvDevice.ROKU_PORT, platform = TvPlatform.ROKU)
        val stick = tv.copy(isStreamingPlayer = true)
        assertEquals(TvCapability.entries.toSet() - TvCapability.MICROPHONE, tv.capabilities)
        assertEquals(emptySet<TvCapability>(), stick.capabilities)
        assertEquals("Roku", tvTypeLabel(stick, TvConnectionState()))
        assertEquals("Samsung", tvTypeLabel(tv.copy(platform = TvPlatform.SAMSUNG), TvConnectionState()))
    }

    @Test
    fun savedRokusKeepWhetherTheyAreSticks() {
        val stick = TvDevice(
            "Bedroom Roku", "192.168.1.31", TvDevice.ROKU_PORT,
            platform = TvPlatform.ROKU, isStreamingPlayer = true, macAddresses = listOf("B0:A7:37:96:4D:FA"),
        )
        val encoded = AppShortcutPreferences.encodeTvDevices(listOf(stick))
        assertEquals(listOf(stick), AppShortcutPreferences.decodeTvDevices(encoded))
    }
}
