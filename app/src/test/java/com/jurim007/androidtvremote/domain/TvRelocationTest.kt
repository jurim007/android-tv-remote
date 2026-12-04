package com.jurim007.androidtvremote.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TvRelocationTest {
    private val roku = TvDevice(
        "Bedroom Roku", "192.168.1.20", TvDevice.ROKU_PORT,
        platform = TvPlatform.ROKU, deviceId = "x00400abcdef", isStreamingPlayer = true,
    )
    private val android = TvDevice(
        "TCL", "192.168.1.30", serverCertificateFingerprint = "AA:BB:CC",
        usesUniqueClientIdentity = true, isGoogleTv = true, macAddresses = listOf("A8:23:FE:01:02:03"),
    )

    private fun found(host: String, id: String?, platform: TvPlatform = TvPlatform.ROKU, name: String = host) =
        TvDevice(name, host, TvDevice.ROKU_PORT, platform = platform, deviceId = id)

    @Test
    fun theSameTvAtANewAddressIsFound() {
        val result = findRelocatedTv(roku, listOf(found("192.168.1.99", "other"), found("192.168.1.45", "x00400abcdef")))
        assertEquals(RelocationMatch.Found(roku.copy(host = "192.168.1.45")), result)
    }

    @Test
    fun nothingMatchesWhenTheTvIsNotOnTheNetwork() {
        assertEquals(RelocationMatch.NotFound, findRelocatedTv(roku, listOf(found("192.168.1.99", "other"))))
        assertEquals(RelocationMatch.NotFound, findRelocatedTv(roku, emptyList()))
    }

    @Test
    fun twoAddressesClaimingTheSameIdentityAreNotGuessed() {
        val result = findRelocatedTv(
            roku,
            listOf(found("192.168.1.45", "x00400abcdef"), found("192.168.1.46", "x00400abcdef")),
        )
        assertEquals(RelocationMatch.Ambiguous, result)
    }

    @Test
    fun aTvWithTheSameNameButAnotherIdentityIsNeverPicked() {
        val sameName = found("192.168.1.45", "someone-elses-roku", name = roku.name)
        val noIdentity = found("192.168.1.46", null, name = roku.name)
        assertEquals(RelocationMatch.NotFound, findRelocatedTv(roku, listOf(sameName, noIdentity)))
    }

    @Test
    fun aTvSavedWithoutAnIdentityIsNeverMoved() {
        val unidentified = roku.copy(deviceId = null)
        assertEquals(RelocationMatch.NotFound, findRelocatedTv(unidentified, listOf(found("192.168.1.45", null))))
    }

    @Test
    fun anotherPlatformWithTheSameIdIsIgnored() {
        val samsung = found("192.168.1.45", "x00400abcdef", platform = TvPlatform.SAMSUNG)
        assertEquals(RelocationMatch.NotFound, findRelocatedTv(roku, listOf(samsung)))
    }

    @Test
    fun theOldAddressItselfIsNotAMove() {
        assertEquals(RelocationMatch.NotFound, findRelocatedTv(roku, listOf(found(roku.host, "x00400abcdef"))))
    }

    @Test
    fun androidTvIsMatchedByItsCertificateAndKeepsEverythingElse() {
        val moved = TvDevice("192.168.1.77", "192.168.1.77", 6466, serverCertificateFingerprint = "aa:bb:cc")
        val result = findRelocatedTv(android, listOf(moved))
        assertEquals(RelocationMatch.Found(android.copy(host = "192.168.1.77")), result)
        val stranger = TvDevice(android.name, "192.168.1.78", 6466, serverCertificateFingerprint = "DD:EE:FF")
        assertEquals(RelocationMatch.NotFound, findRelocatedTv(android, listOf(stranger)))
    }
}
