package com.jurim007.androidtvremote.data

import com.jurim007.androidtvremote.data.roku.RokuRemoteController
import com.jurim007.androidtvremote.data.samsung.SamsungRemoteController
import com.jurim007.androidtvremote.domain.RelocationMatch
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvPlatform
import com.jurim007.androidtvremote.domain.findRelocatedTv
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Runs the identity lookups the app uses to find a moved TV against the fake TVs in `tools/`.
 * Skipped unless FAKE_TV_HOST names the machine running them, e.g.
 * `python3 tools/fake_roku.py --no-ssdp --serial ABC123` and
 * `python3 tools/fake_samsung_tv.py --no-ssdp --udn 11111111-2222-3333-4444-555555555555`, then
 * `FAKE_TV_HOST=127.0.0.1 FAKE_ROKU_SERIAL=ABC123 FAKE_SAMSUNG_UDN=11111111-… ./gradlew :app:testDebugUnitTest`.
 */
class FakeTvRelocationTest {
    private val host: String? = System.getenv("FAKE_TV_HOST")

    @Test
    fun aSavedRokuIsFoundAtTheFakeRokusAddress() {
        assumeTrue(host != null)
        val serial = RokuRemoteController.readDeviceInfo(host!!)?.serial
        assertEquals(System.getenv("FAKE_ROKU_SERIAL")?.lowercase(), serial)
        val saved = TvDevice("Roku", "192.168.250.1", TvDevice.ROKU_PORT, platform = TvPlatform.ROKU, deviceId = serial)
        val discovered = TvDevice(host, host, TvDevice.ROKU_PORT, platform = TvPlatform.ROKU, deviceId = serial)
        assertEquals(RelocationMatch.Found(saved.copy(host = host)), findRelocatedTv(saved, listOf(discovered)))
        val stranger = saved.copy(deviceId = "another-roku")
        assertEquals(RelocationMatch.NotFound, findRelocatedTv(stranger, listOf(discovered)))
    }

    @Test
    fun aSavedSamsungIsFoundAtTheFakeTvsAddress() {
        assumeTrue(host != null)
        val id = SamsungRemoteController.readDeviceInfo(host!!)?.id
        assertEquals(System.getenv("FAKE_SAMSUNG_UDN")?.lowercase(), id)
        val saved = TvDevice(
            "Samsung", "192.168.250.2", TvDevice.SAMSUNG_PORT, serverCertificateFingerprint = "AA",
            platform = TvPlatform.SAMSUNG, clientKey = "token", deviceId = id,
        )
        val discovered = TvDevice(host, host, TvDevice.SAMSUNG_PORT, platform = TvPlatform.SAMSUNG, deviceId = id)
        assertEquals(RelocationMatch.Found(saved.copy(host = host)), findRelocatedTv(saved, listOf(discovered)))
    }
}
