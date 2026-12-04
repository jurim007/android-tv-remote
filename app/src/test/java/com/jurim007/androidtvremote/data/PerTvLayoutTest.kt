package com.jurim007.androidtvremote.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.jurim007.androidtvremote.domain.RemoteOption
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerTvLayoutTest {
    private val folder: File = Files.createTempDirectory("layouts").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val preferences = AppShortcutPreferences(
        PreferenceDataStoreFactory.create(scope = scope) { File(folder, "test.preferences_pb") },
    )

    private val living = TvDevice("Living Room", "192.168.1.30", serverCertificateFingerprint = "AA:BB")
    private val bedroom = TvDevice(
        "Bedroom", "192.168.1.40", TvDevice.ROKU_PORT, platform = TvPlatform.ROKU, deviceId = "serial",
    )

    @After
    fun tearDown() {
        scope.cancel()
        folder.deleteRecursively()
    }

    private suspend fun layout() = preferences.remoteLayout.first()

    @Test
    fun theGlobalLayoutIsCopiedToEveryTvAlreadySaved() = runBlocking {
        val legacy = mutablePreferencesOf(
            stringPreferencesKey("saved_tvs") to AppShortcutPreferences.encodeTvDevices(listOf(living, bedroom)),
            stringPreferencesKey("selected_tv_id") to living.id,
            booleanPreferencesKey("show_volume") to false,
            booleanPreferencesKey("touchpad_enabled") to true,
            booleanPreferencesKey("remote_button_vibration") to false,
        )
        val migration = AppShortcutPreferences.layoutMigration
        assertTrue(migration.shouldMigrate(legacy))
        val migrated = migration.migrate(legacy)
        assertFalse(migration.shouldMigrate(migrated))
        for (tv in listOf(living, bedroom)) {
            val layout = AppShortcutPreferences.readLayout(migrated, tv)
            assertFalse(RemoteOption.VOLUME in layout.options)
            assertTrue(RemoteOption.CHANNEL in layout.options)
            assertFalse(RemoteOption.VIBRATION in layout.options)
            assertTrue(layout.touchpadEnabled)
        }
    }

    @Test
    fun twoTvsKeepDifferentLayoutsAndSwitchingFollowsTheSelection() = runBlocking {
        preferences.saveTv(living)
        preferences.saveTv(bedroom)

        preferences.selectTv(living.id)
        preferences.setRemoteOption(RemoteOption.VOLUME, false)
        preferences.setTouchpadEnabled(true)

        preferences.selectTv(bedroom.id)
        preferences.setRemoteOption(RemoteOption.CHANNEL, false)
        var current = layout()
        assertTrue(RemoteOption.VOLUME in current.options)
        assertFalse(RemoteOption.CHANNEL in current.options)
        assertFalse(current.touchpadEnabled)

        preferences.selectTv(living.id)
        current = layout()
        assertEquals(living.id, current.shortcuts.tvId)
        assertFalse(RemoteOption.VOLUME in current.options)
        assertTrue(RemoteOption.CHANNEL in current.options)
        assertTrue(current.touchpadEnabled)
    }

    @Test
    fun vibrationStaysTheSameForEveryTv() = runBlocking {
        preferences.saveTv(living)
        preferences.saveTv(bedroom)
        preferences.setRemoteOption(RemoteOption.VIBRATION, false)
        preferences.selectTv(living.id)
        assertFalse(RemoteOption.VIBRATION in layout().options)
    }

    @Test
    fun aNewTvStartsFromTheLayoutInUse() = runBlocking {
        preferences.saveTv(living)
        preferences.setRemoteOption(RemoteOption.MUTE, false)
        preferences.saveTv(bedroom)
        assertEquals(bedroom.id, layout().shortcuts.tvId)
        assertFalse(RemoteOption.MUTE in layout().options)
        // Its layout is its own copy from then on.
        preferences.setRemoteOption(RemoteOption.MUTE, true)
        preferences.selectTv(living.id)
        assertFalse(RemoteOption.MUTE in layout().options)
    }

    @Test
    fun theFirstTvStartsFromTheDefaultLayout() = runBlocking {
        preferences.setRemoteOption(RemoteOption.SOURCE, false)
        preferences.saveTv(living)
        assertFalse(RemoteOption.SOURCE in layout().options)
    }

    @Test
    fun removingATvDeletesItsLayout() = runBlocking {
        preferences.saveTv(living)
        preferences.saveTv(bedroom)
        preferences.setRemoteOption(RemoteOption.VOLUME, false)
        preferences.removeTv(bedroom.id)
        // Added again, it starts from the layout in use instead of its old one.
        preferences.selectTv(living.id)
        preferences.saveTv(bedroom)
        assertEquals(bedroom.id, layout().shortcuts.tvId)
        assertTrue(RemoteOption.VOLUME in layout().options)
    }

    @Test
    fun withNoTvSelectedTheDefaultLayoutIsShownAndEdited() = runBlocking {
        preferences.saveTv(living)
        preferences.setRemoteOption(RemoteOption.VOLUME, false)
        preferences.removeTv(living.id)
        var current = layout()
        assertNull(current.shortcuts.tvId)
        assertTrue(RemoteOption.VOLUME in current.options)

        preferences.setRemoteOption(RemoteOption.CHANNEL, false)
        preferences.setTouchpadEnabled(true)
        current = layout()
        assertFalse(RemoteOption.CHANNEL in current.options)
        assertTrue(current.touchpadEnabled)
    }

    @Test
    fun restoringDefaultsResetsOnlyTheSelectedTv() = runBlocking {
        preferences.saveTv(living)
        preferences.setRemoteOption(RemoteOption.VOLUME, false)
        preferences.saveTv(bedroom)
        preferences.restoreRemoteDefaults(bedroom.id)
        assertTrue(RemoteOption.VOLUME in layout().options)
        preferences.selectTv(living.id)
        assertFalse(RemoteOption.VOLUME in layout().options)
    }

    @Test
    fun aLayoutFollowsTheTvWhenItsIdentityIsLearnedOrItMoves() = runBlocking {
        val unidentified = bedroom.copy(deviceId = null)
        preferences.saveTv(unidentified)
        preferences.setRemoteOption(RemoteOption.SOURCE, false)
        preferences.setDeviceId(unidentified.id, "serial")
        assertFalse(RemoteOption.SOURCE in layout().options)

        val moved = bedroom.copy(host = "192.168.1.99")
        assertTrue(preferences.relocateTv(bedroom, moved))
        assertEquals(moved.id, layout().shortcuts.tvId)
        assertFalse(RemoteOption.SOURCE in layout().options)
    }
}
