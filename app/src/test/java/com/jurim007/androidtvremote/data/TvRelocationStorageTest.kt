package com.jurim007.androidtvremote.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.jurim007.androidtvremote.domain.TvAppShortcut
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvPlatform
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvRelocationStorageTest {
    private val folder: File = Files.createTempDirectory("relocation").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val preferences = AppShortcutPreferences(
        PreferenceDataStoreFactory.create(scope = scope) { File(folder, "test.preferences_pb") },
    )

    private val tv = TvDevice(
        "Living Room", "192.168.1.30", serverCertificateFingerprint = "AA:BB:CC",
        usesUniqueClientIdentity = true, isGoogleTv = true,
    )
    private val other = TvDevice("Bedroom", "192.168.1.40", TvDevice.ROKU_PORT, platform = TvPlatform.ROKU, deviceId = "serial")
    private val shortcuts = listOf(TvAppShortcut("Netflix", "com.netflix.ninja"), TvAppShortcut("Kodi", "org.xbmc.kodi"))

    @After
    fun tearDown() {
        scope.cancel()
        folder.deleteRecursively()
    }

    @Test
    fun movingATvKeepsItsLayoutShortcutsAndSettings() = runBlocking {
        preferences.saveTv(other)
        preferences.saveTv(tv)
        preferences.selectTv(tv.id)
        preferences.saveShortcuts(tv.id, shortcuts)
        preferences.setTclInputsEnabled(tv.id, true)
        preferences.setTouchpadEnabled(true)

        val moved = tv.copy(host = "192.168.1.77")
        assertTrue(preferences.relocateTv(tv, moved))

        val saved = preferences.savedTvs.first()
        assertEquals(listOf(other, moved).map { it.id }.toSet(), saved.map { it.id }.toSet())
        assertEquals(moved, saved.single { it.id == moved.id })
        assertEquals(moved.id, preferences.selectedTvId.first())
        assertEquals(setOf(moved.id), preferences.tclInputsTvIds.first())
        val layout = preferences.remoteLayout.first()
        assertEquals(moved.id, layout.shortcuts.tvId)
        assertEquals(shortcuts, layout.shortcuts.items)
        assertTrue(layout.touchpadEnabled)
        assertFalse(preferences.hasSavedShortcuts(tv.id))
    }

    @Test
    fun aMoveOntoAnotherSavedTvsAddressChangesNothing() = runBlocking {
        preferences.saveTv(other)
        preferences.saveTv(tv)
        preferences.saveShortcuts(tv.id, shortcuts)
        val clash = tv.copy(host = other.host, port = other.port)
        assertFalse(preferences.relocateTv(tv, clash))
        assertEquals(setOf(tv.id, other.id), preferences.savedTvs.first().map { it.id }.toSet())
        assertTrue(preferences.hasSavedShortcuts(tv.id))
    }
}
