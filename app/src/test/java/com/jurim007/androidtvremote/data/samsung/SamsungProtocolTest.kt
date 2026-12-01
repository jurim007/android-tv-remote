package com.jurim007.androidtvremote.data.samsung

import com.jurim007.androidtvremote.data.net.SsdpDiscovery
import com.jurim007.androidtvremote.domain.RemoteCommand
import com.jurim007.androidtvremote.domain.TvAppCatalog
import com.jurim007.androidtvremote.domain.TvAppShortcut
import com.jurim007.androidtvremote.domain.TvCapability
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvInstalledApp
import com.jurim007.androidtvremote.domain.TvPlatform
import java.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Message formats follow samsungtvws 3.0.7 (remote.py, rest.py, event.py). */
class SamsungProtocolTest {
    @Test
    fun channelUrlSendsTheNameInBase64AndTheSavedToken() {
        val url = SamsungProtocol.channelUrl("192.168.1.20", 8002, "token+/=")
        assertEquals("/api/v2/channels/samsung.remote.control", url.encodedPath)
        assertEquals(8002, url.port)
        assertEquals("TVControl", String(Base64.getDecoder().decode(url.queryParameter("name"))))
        assertEquals("token+/=", url.queryParameter("token"))
        assertNull(SamsungProtocol.channelUrl("192.168.1.20", 8002, null).queryParameter("token"))
    }

    @Test
    fun keysUseSendRemoteKeyMessages() {
        val message = SamsungProtocol.key("KEY_VOLUP")
        assertEquals("ms.remote.control", message.getString("method"))
        val params = message.getJSONObject("params")
        assertEquals("Click", params.getString("Cmd"))
        assertEquals("KEY_VOLUP", params.getString("DataOfCmd"))
        assertEquals("false", params.getString("Option"))
        assertEquals("SendRemoteKey", params.getString("TypeOfRemote"))
        assertEquals("Press", SamsungProtocol.key("KEY_UP", SamsungProtocol.KeyAction.PRESS).getJSONObject("params").getString("Cmd"))
        assertEquals("Release", SamsungProtocol.key("KEY_UP", SamsungProtocol.KeyAction.RELEASE).getJSONObject("params").getString("Cmd"))
    }

    @Test
    fun remoteButtonsMapToSamsungKeys() {
        val expected = mapOf(
            RemoteCommand.Select to "KEY_ENTER",
            RemoteCommand.Back to "KEY_RETURN",
            RemoteCommand.Home to "KEY_HOME",
            RemoteCommand.VolumeDown to "KEY_VOLDOWN",
            RemoteCommand.Mute to "KEY_MUTE",
            RemoteCommand.ChannelUp to "KEY_CHUP",
            RemoteCommand.Source to "KEY_SOURCE",
            RemoteCommand.Power to "KEY_POWER",
        )
        expected.forEach { (command, key) -> assertEquals(key, SamsungProtocol.keyName(command)) }
        assertNull(SamsungProtocol.keyName(RemoteCommand.SendText("hi")))
    }

    @Test
    fun textIsSentAsBase64AndFinishedWithInputEnd() {
        val params = SamsungProtocol.inputString("héllo").getJSONObject("params")
        assertEquals("héllo", String(Base64.getDecoder().decode(params.getString("Cmd")), Charsets.UTF_8))
        assertEquals("base64", params.getString("DataOfCmd"))
        assertEquals("SendInputString", params.getString("TypeOfRemote"))
        assertEquals("SendInputEnd", SamsungProtocol.inputEnd().getJSONObject("params").getString("TypeOfRemote"))
        val announce = SamsungProtocol.textReceived()
        assertEquals("ms.channel.emit", announce.getString("method"))
        assertEquals("custom.remote.textReceived", announce.getJSONObject("params").getString("event"))
    }

    @Test
    fun appsAreListedAndLaunchedThroughChannelEvents() {
        val request = SamsungProtocol.installedAppsRequest().getJSONObject("params")
        assertEquals("ed.installedApp.get", request.getString("event"))
        assertEquals("host", request.getString("to"))
        val webApp = SamsungProtocol.launchApp("app-web", 2).getJSONObject("params").getJSONObject("data")
        assertEquals("DEEP_LINK", webApp.getString("action_type"))
        assertEquals("app-web", webApp.getString("appId"))
        val native = SamsungProtocol.launchApp("app-native", 4).getJSONObject("params").getJSONObject("data")
        assertEquals("NATIVE_LAUNCH", native.getString("action_type"))
    }

    @Test
    fun connectEventsCarryTheToken() {
        val event = JSONObject("""{"event":"ms.channel.connect","data":{"id":"x","token":"12345678"}}""")
        assertEquals("12345678", SamsungProtocol.connectToken(event))
        assertNull(SamsungProtocol.connectToken(JSONObject("""{"event":"ms.channel.connect","data":{"id":"x"}}""")))
    }

    @Test
    fun installedAppsAreParsedWithTheirTypes() {
        val event = JSONObject(
            """{"event":"ed.installedApp.get","from":"host","data":{"data":[
                {"appId":"app-youtube","app_type":2,"name":"YouTube","icon":"/opt/icon.png"},
                {"appId":"app-netflix","app_type":4,"name":"Netflix"},
                {"appId":"app-youtube","app_type":2,"name":"Duplicate"},
                {"name":"No id"}
            ]}}""",
        )
        val parsed = SamsungProtocol.parseInstalledApps(event)!!
        assertEquals(listOf(TvInstalledApp("app-youtube", "YouTube"), TvInstalledApp("app-netflix", "Netflix")), parsed.apps)
        assertEquals(mapOf("app-youtube" to 2, "app-netflix" to 4), parsed.types)
        assertNull(SamsungProtocol.parseInstalledApps(JSONObject("""{"event":"ed.installedApp.get"}""")))
    }

    @Test
    fun deviceInfoGivesTheNameAndWakeOnLanAddress() {
        val info = SamsungProtocol.parseDeviceInfo(
            """{"device":{"name":"[TV] Living Room","wifiMac":"a0-d0-5b-01-02-03","modelName":"QE55Q60","TokenAuthSupport":"true"},
               "name":"[TV] Living Room","type":"Samsung SmartTV"}""",
        )!!
        assertEquals("[TV] Living Room", info.name)
        assertEquals(listOf("A0:D0:5B:01:02:03"), info.macAddresses)
        assertEquals("QE55Q60", info.model)
        assertNull(SamsungProtocol.parseDeviceInfo("""{"name":"not a samsung"}"""))
        assertNull(SamsungProtocol.parseDeviceInfo("<html>"))
    }

    @Test
    fun ssdpRepliesFromTizenRemoteReceiversAreRecognized() {
        val reply = "HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=1800\r\nLOCATION: http://192.168.1.20:7678/nservice/\r\n" +
            "ST: urn:samsung.com:device:RemoteControlReceiver:1\r\n" +
            "USN: uuid:1234::urn:samsung.com:device:RemoteControlReceiver:1\r\n\r\n"
        assertEquals(
            "http://192.168.1.20:7678/nservice/",
            SsdpDiscovery.parseResponse(reply, "urn:samsung.com:device:RemoteControlReceiver:1")?.get("LOCATION"),
        )
        assertNull(SsdpDiscovery.parseResponse(reply, "roku:ecp"))
    }

    @Test
    fun samsungAppsAreMatchedByTitleWithoutHardcodedIds() {
        val installed = listOf(
            TvInstalledApp("app-tv-plus", "Samsung TV Plus"),
            TvInstalledApp("app-netflix", "Netflix"),
            TvInstalledApp("app-youtube", "YouTube"),
        )
        assertEquals(
            listOf(TvAppShortcut("YouTube", "app-youtube"), TvAppShortcut("Netflix", "app-netflix")),
            TvAppCatalog.defaultShortcuts(TvPlatform.SAMSUNG, installed),
        )
        assertEquals("app-netflix", TvAppCatalog.resolveId(TvPlatform.SAMSUNG, "com.netflix.ninja", installed))
        assertEquals("samsung.svg", TvAppCatalog.match("app-tv-plus", "Samsung TV Plus")?.iconAsset)
        // No Samsung ID has been verified, so nothing is translated without the TV's app list.
        assertNull(TvAppCatalog.translate(TvAppShortcut("Netflix", "com.netflix.ninja"), TvPlatform.SAMSUNG))
        assertEquals(emptyList<TvAppShortcut>(), TvAppCatalog.defaultShortcuts(TvPlatform.SAMSUNG, null))
    }

    @Test
    fun samsungTvsHaveEveryControlButTheMicrophone() {
        val tv = TvDevice("Samsung", "192.168.1.20", TvDevice.SAMSUNG_PORT, platform = TvPlatform.SAMSUNG)
        assertFalse(TvCapability.MICROPHONE in tv.capabilities)
        assertTrue(tv.capabilities.containsAll(listOf(TvCapability.POWER, TvCapability.VOLUME, TvCapability.SOURCE)))
    }
}
