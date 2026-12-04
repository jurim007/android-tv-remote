package com.jurim007.androidtvremote.data

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jurim007.androidtvremote.domain.MAX_TV_SHORTCUTS
import com.jurim007.androidtvremote.domain.RemoteOption
import com.jurim007.androidtvremote.domain.TvAppCatalog
import com.jurim007.androidtvremote.domain.TvAppShortcut
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvPlatform
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.preferencesDataStore by preferencesDataStore(
    name = "remote_preferences",
    produceMigrations = {
        listOf(AppShortcutPreferences.shortcutMigration, AppShortcutPreferences.layoutMigration)
    },
)

data class SelectedTvShortcuts(val tvId: String?, val items: List<TvAppShortcut>)

internal data class RemoteLayoutPreferences(
    val shortcuts: SelectedTvShortcuts,
    val touchpadEnabled: Boolean,
    val options: Set<RemoteOption>,
    val savedTvs: List<TvDevice>,
)

/** A TV's own remote layout: which controls show, and D-pad or touchpad. */
internal data class TvLayout(val options: Set<RemoteOption>, val touchpadEnabled: Boolean) {
    companion object {
        val DEFAULT = TvLayout(RemoteOption.defaults.filter { it.perTv }.toSet(), touchpadEnabled = false)
    }
}

class AppShortcutPreferences internal constructor(private val dataStore: DataStore<Preferences>) {
    constructor(context: Context) : this(context.preferencesDataStore)

    internal val remoteLayout: Flow<RemoteLayoutPreferences> = dataStore.data
        .catch { error ->
            if (error !is IOException) throw error
            emit(emptyPreferences())
        }
        .map { preferences ->
            val tvId = preferences[SELECTED_TV_ID]
            val savedTvs = preferences[SAVED_TVS]?.let(::decodeTvDevices).orEmpty()
            val platform = savedTvs.firstOrNull { it.id == tvId }?.platform ?: TvPlatform.ANDROID_TV
            val shortcuts = preferences[shortcutKey(tvId)]?.let(::decodeShortcuts)
                ?: TvAppCatalog.defaultShortcuts(platform, installed = null)
            // Read from the same snapshot as the selection, so switching TVs switches at once.
            val layout = readLayout(preferences, savedTvs.firstOrNull { it.id == tvId })
            RemoteLayoutPreferences(
                shortcuts = SelectedTvShortcuts(tvId, shortcuts.take(MAX_TV_SHORTCUTS)),
                touchpadEnabled = layout.touchpadEnabled,
                options = layout.options,
                savedTvs = savedTvs,
            )
        }

    val shortcuts: Flow<SelectedTvShortcuts> = remoteLayout.map { it.shortcuts }
    val remoteOptions: Flow<Set<RemoteOption>> = remoteLayout.map { it.options }

    /** Changes [option] for the selected TV, or for the default layout when no TV is selected. */
    suspend fun setRemoteOption(option: RemoteOption, enabled: Boolean) {
        dataStore.edit { preferences ->
            val tv = selectedTv(preferences)
            if (option.perTv && tv != null) {
                val layout = readLayout(preferences, tv)
                val options = if (enabled) layout.options + option else layout.options - option
                preferences[layoutKey(tv)] = encodeLayout(layout.copy(options = options))
            } else {
                preferences[optionKeys.getValue(option)] = enabled
            }
        }
    }

    val savedTvs: Flow<List<TvDevice>> = dataStore.data.map { preferences ->
        preferences[SAVED_TVS]?.let(::decodeTvDevices).orEmpty()
    }

    val selectedTvId: Flow<String?> = dataStore.data.map { preferences ->
        preferences[SELECTED_TV_ID]
    }

    val tclInputsTvIds: Flow<Set<String>> = dataStore.data.map { preferences ->
        preferences[TCL_INPUTS_TV_IDS].orEmpty()
    }

    suspend fun setTclInputsEnabled(deviceId: String, enabled: Boolean) {
        dataStore.edit { preferences ->
            val tvIds = preferences[TCL_INPUTS_TV_IDS].orEmpty()
            preferences[TCL_INPUTS_TV_IDS] = if (enabled) tvIds + deviceId else tvIds - deviceId
        }
    }

    /** Whether shortcuts were saved for the TV, as opposed to showing its defaults. */
    suspend fun hasSavedShortcuts(tvId: String): Boolean =
        dataStore.data.first()[shortcutKey(tvId)] != null

    suspend fun saveShortcuts(tvId: String?, shortcuts: List<TvAppShortcut>) {
        dataStore.edit { preferences ->
            if (tvId == null || preferences[SAVED_TVS]?.let(::decodeTvDevices).orEmpty().any { it.id == tvId }) {
                preferences[shortcutKey(tvId)] = encodeShortcuts(shortcuts.take(MAX_TV_SHORTCUTS))
            }
        }
    }

    /** Picks D-pad or touchpad for the selected TV, or for the default layout. */
    suspend fun setTouchpadEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            val tv = selectedTv(preferences)
            if (tv != null) {
                preferences[layoutKey(tv)] = encodeLayout(readLayout(preferences, tv).copy(touchpadEnabled = enabled))
            } else {
                preferences[TOUCHPAD_ENABLED] = enabled
            }
        }
    }

    /**
     * Resets [tvId]'s layout, shortcuts and Source setting to the app defaults, or the default
     * layout when [tvId] is null. Phone-wide settings such as vibration are reset too; other TVs
     * keep their layouts.
     */
    suspend fun restoreRemoteDefaults(tvId: String?) {
        dataStore.edit { preferences ->
            val tv = tvId?.let { id -> savedTvsOf(preferences).firstOrNull { it.id == id } }
            preferences.remove(shortcutKey(tvId))
            RemoteOption.entries.filterNot { it.perTv }.forEach { preferences.remove(optionKeys.getValue(it)) }
            if (tv != null) {
                preferences[layoutKey(tv)] = encodeLayout(TvLayout.DEFAULT)
                preferences[TCL_INPUTS_TV_IDS] = preferences[TCL_INPUTS_TV_IDS].orEmpty() - tv.id
            } else {
                preferences.remove(TOUCHPAD_ENABLED)
                optionKeys.values.forEach { preferences.remove(it) }
            }
        }
    }

    suspend fun saveTv(device: TvDevice) {
        when (device.platform) {
            // Roku TVs have no pairing; any TV that answers its control API can be saved.
            TvPlatform.ROKU -> Unit
            TvPlatform.WEBOS -> require(device.serverCertificateFingerprint != null && device.clientKey != null) {
                "A webOS TV must accept the connection before it can be saved."
            }
            TvPlatform.ANDROID_TV, TvPlatform.SAMSUNG -> requireNotNull(device.serverCertificateFingerprint) {
                "A TV must complete pairing before it can be saved."
            }
        }
        dataStore.edit { preferences ->
            val devices = preferences[SAVED_TVS]?.let(::decodeTvDevices).orEmpty()
            // Pairing again doesn't repeat the Google TV detection, so keep the earlier result.
            val previous = devices.firstOrNull { it.id == device.id }
            val saved = if (device.isGoogleTv == null) device.copy(isGoogleTv = previous?.isGoogleTv) else device
            preferences[SAVED_TVS] =
                encodeTvDevices(devices.filterNot { it.id == device.id } + saved)
            if (preferences[layoutKey(saved)] == null) {
                // A TV paired again keeps its layout; a new TV starts from the one in use.
                val layout = previous?.let { preferences[layoutKey(it)] }
                    ?: encodeLayout(readLayout(preferences, selectedTv(preferences, devices)))
                preferences[layoutKey(saved)] = layout
                previous?.let { if (layoutKey(it) != layoutKey(saved)) preferences.remove(layoutKey(it)) }
            }
            if (devices.isEmpty()) {
                val unassigned = shortcutKey(null)
                val destination = shortcutKey(device.id)
                if (preferences[destination] == null) {
                    preferences[unassigned]?.let { encoded ->
                        if (device.platform == TvPlatform.ANDROID_TV) {
                            preferences[destination] = encoded
                        } else {
                            // Shortcuts added before any TV was paired use Android package IDs.
                            decodeShortcuts(encoded)
                                .mapNotNull { TvAppCatalog.translate(it, device.platform) }
                                .takeIf { it.isNotEmpty() }
                                ?.let { preferences[destination] = encodeShortcuts(it) }
                        }
                    }
                }
                preferences.remove(unassigned)
            }
            preferences[SELECTED_TV_ID] = device.id
        }
    }

    suspend fun renameTv(deviceId: String, name: String) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Enter a TV name." }
        dataStore.edit { preferences ->
            val devices = preferences[SAVED_TVS]?.let(::decodeTvDevices) ?: return@edit
            preferences[SAVED_TVS] = encodeTvDevices(
                devices.map { if (it.id == deviceId) it.copy(name = trimmed) else it },
            )
        }
    }

    suspend fun setGoogleTv(deviceId: String, isGoogleTv: Boolean) {
        dataStore.edit { preferences ->
            val devices = preferences[SAVED_TVS]?.let(::decodeTvDevices) ?: return@edit
            if (devices.none { it.id == deviceId && it.isGoogleTv != isGoogleTv }) return@edit
            preferences[SAVED_TVS] = encodeTvDevices(
                devices.map { if (it.id == deviceId) it.copy(isGoogleTv = isGoogleTv) else it },
            )
        }
    }

    /** Fills in a saved TV's stable identifier, learned the first time it connects after an update. */
    suspend fun setDeviceId(tvId: String, deviceId: String) {
        dataStore.edit { preferences ->
            val devices = preferences[SAVED_TVS]?.let(::decodeTvDevices) ?: return@edit
            val tv = devices.firstOrNull { it.id == tvId && it.deviceId != deviceId } ?: return@edit
            preferences[SAVED_TVS] = encodeTvDevices(
                devices.map { if (it.id == tvId) it.copy(deviceId = deviceId) else it },
            )
            moveLayout(preferences, tv, tv.copy(deviceId = deviceId))
        }
    }

    /**
     * Moves a saved TV to its new address, keeping its pairing, shortcuts, Source setting and
     * selection. Returns false, changing nothing, if the TV isn't saved or another saved TV
     * already uses the new address.
     */
    suspend fun relocateTv(old: TvDevice, moved: TvDevice): Boolean {
        var relocated = false
        dataStore.edit { preferences ->
            val devices = preferences[SAVED_TVS]?.let(::decodeTvDevices).orEmpty()
            val saved = devices.firstOrNull { it.id == old.id } ?: return@edit
            if (moved.id != old.id && devices.any { it.id == moved.id }) return@edit
            preferences[SAVED_TVS] = encodeTvDevices(
                devices.map { if (it.id == old.id) saved.copy(host = moved.host, port = moved.port) else it },
            )
            preferences[shortcutKey(old.id)]?.let { shortcuts ->
                preferences.remove(shortcutKey(old.id))
                preferences[shortcutKey(moved.id)] = shortcuts
            }
            moveLayout(preferences, saved, saved.copy(host = moved.host, port = moved.port))
            val tclTvs = preferences[TCL_INPUTS_TV_IDS].orEmpty()
            if (old.id in tclTvs) preferences[TCL_INPUTS_TV_IDS] = tclTvs - old.id + moved.id
            if (preferences[SELECTED_TV_ID] == old.id) preferences[SELECTED_TV_ID] = moved.id
            relocated = true
        }
        return relocated
    }

    suspend fun selectTv(deviceId: String): Boolean {
        val updated = dataStore.edit { preferences ->
            val devices = preferences[SAVED_TVS]?.let(::decodeTvDevices).orEmpty()
            if (devices.any { it.id == deviceId }) {
                preferences[SELECTED_TV_ID] = deviceId
            } else if (preferences[SELECTED_TV_ID] == deviceId) {
                preferences.remove(SELECTED_TV_ID)
            }
        }
        return updated[SELECTED_TV_ID] == deviceId
    }

    suspend fun removeTv(deviceId: String) {
        dataStore.edit { preferences ->
            val devices = preferences[SAVED_TVS]?.let(::decodeTvDevices).orEmpty()
            val removed = devices.filter { it.id == deviceId }
            val remaining = devices.filterNot { it.id == deviceId }
            preferences[SAVED_TVS] = encodeTvDevices(remaining)
            // Another saved entry for the same TV still uses a shared layout.
            removed.map(::layoutKey).filterNot { key -> remaining.any { layoutKey(it) == key } }
                .forEach { preferences.remove(it) }
            preferences[TCL_INPUTS_TV_IDS] = preferences[TCL_INPUTS_TV_IDS].orEmpty() - deviceId
            if (preferences[SELECTED_TV_ID] == deviceId) {
                preferences.remove(SELECTED_TV_ID)
            }
        }
    }

    private fun selectedTv(preferences: Preferences, devices: List<TvDevice> = savedTvsOf(preferences)): TvDevice? =
        devices.firstOrNull { it.id == preferences[SELECTED_TV_ID] }

    /** Moves a TV's layout when the key it is stored under changes, unless one is already there. */
    private fun moveLayout(preferences: MutablePreferences, from: TvDevice, to: TvDevice) {
        val source = layoutKey(from)
        val destination = layoutKey(to)
        if (source == destination) return
        val layout = preferences[source] ?: return
        preferences.remove(source)
        if (preferences[destination] == null) preferences[destination] = layout
    }

    internal companion object {
        val optionKeys = RemoteOption.entries.associateWith { booleanPreferencesKey(it.preferenceKey) }
        val TV_APP_SHORTCUTS = stringPreferencesKey("tv_app_shortcuts")
        val TOUCHPAD_ENABLED = booleanPreferencesKey("touchpad_enabled")
        val SAVED_TVS = stringPreferencesKey("saved_tvs")
        val SELECTED_TV_ID = stringPreferencesKey("selected_tv_id")
        val TCL_INPUTS_TV_IDS = stringSetPreferencesKey("tcl_inputs_tv_ids")

        private val SHORTCUTS_MIGRATED = booleanPreferencesKey("tv_app_shortcuts_migrated")
        private val LAYOUTS_MIGRATED = booleanPreferencesKey("per_tv_layouts_migrated")

        private fun savedTvsOf(preferences: Preferences): List<TvDevice> =
            preferences[SAVED_TVS]?.let(::decodeTvDevices).orEmpty()

        /** A TV's layout follows its stable identity, or its address until that is known. */
        fun layoutKey(tv: TvDevice) = stringPreferencesKey("remote_layout_for_${tv.stableId ?: tv.id}")

        /** The layout shown when no TV is selected, kept in the original app-wide keys. */
        private fun readDefaultLayout(preferences: Preferences) = TvLayout(
            options = RemoteOption.entries.filter { it.perTv && (preferences[optionKeys.getValue(it)] ?: it.enabledByDefault) }.toSet(),
            touchpadEnabled = preferences[TOUCHPAD_ENABLED] ?: false,
        )

        /** [tv]'s layout (or the default layout) plus the phone-wide options. */
        fun readLayout(preferences: Preferences, tv: TvDevice?): TvLayout {
            val layout = tv?.let { preferences[layoutKey(it)] }?.let(::decodeLayout) ?: readDefaultLayout(preferences)
            val phoneWide = RemoteOption.entries.filter {
                !it.perTv && (preferences[optionKeys.getValue(it)] ?: it.enabledByDefault)
            }
            return layout.copy(options = layout.options + phoneWide)
        }

        fun encodeLayout(layout: TvLayout): String = JSONObject().apply {
            RemoteOption.entries.filter { it.perTv }.forEach { put(it.preferenceKey, it in layout.options) }
            put(TOUCHPAD_ENABLED.name, layout.touchpadEnabled)
        }.toString()

        fun decodeLayout(encoded: String): TvLayout? = try {
            val json = JSONObject(encoded)
            TvLayout(
                options = RemoteOption.entries.filter { it.perTv && json.optBoolean(it.preferenceKey, it.enabledByDefault) }.toSet(),
                touchpadEnabled = json.optBoolean(TOUCHPAD_ENABLED.name, false),
            )
        } catch (_: org.json.JSONException) {
            null
        }

        /** Gives every TV saved before layouts were per TV a copy of the layout it was using. */
        val layoutMigration = object : DataMigration<Preferences> {
            override suspend fun shouldMigrate(currentData: Preferences): Boolean =
                currentData[LAYOUTS_MIGRATED] != true

            override suspend fun migrate(currentData: Preferences): Preferences =
                currentData.toMutablePreferences().apply {
                    val layout = encodeLayout(readDefaultLayout(currentData))
                    savedTvsOf(currentData).forEach { tv ->
                        if (this[layoutKey(tv)] == null) this[layoutKey(tv)] = layout
                    }
                    this[LAYOUTS_MIGRATED] = true
                }

            override suspend fun cleanUp() = Unit
        }

        private fun shortcutKey(tvId: String?) = stringPreferencesKey(
            if (tvId == null) "unassigned_tv_app_shortcuts" else "tv_app_shortcuts_for_$tvId",
        )

        val shortcutMigration = object : DataMigration<Preferences> {
            override suspend fun shouldMigrate(currentData: Preferences): Boolean =
                currentData[SHORTCUTS_MIGRATED] != true

            override suspend fun migrate(currentData: Preferences): Preferences =
                currentData.toMutablePreferences().apply {
                    currentData[TV_APP_SHORTCUTS]?.let { legacy ->
                        val tvs = currentData[SAVED_TVS]?.let(::decodeTvDevices).orEmpty()
                        val selected = tvs.firstOrNull { it.id == currentData[SELECTED_TV_ID] }
                        val destination = shortcutKey((selected ?: tvs.firstOrNull())?.id)
                        if (this[destination] == null) this[destination] = legacy
                    }
                    this[SHORTCUTS_MIGRATED] = true
                }

            override suspend fun cleanUp() = Unit
        }

        fun encodeShortcuts(shortcuts: List<TvAppShortcut>): String =
            JSONArray().apply {
                shortcuts.forEach { shortcut ->
                    put(
                        JSONObject()
                            .put("name", shortcut.name)
                            .put("packageName", shortcut.packageName)
                            .put("iconUri", shortcut.iconUri),
                    )
                }
            }.toString()

        fun decodeShortcuts(encoded: String): List<TvAppShortcut> {
            val array = JSONArray(encoded)
            return List(array.length()) { index ->
                val item = array.getJSONObject(index)
                TvAppShortcut(
                    name = item.getString("name"),
                    packageName = item.getString("packageName"),
                    iconUri = item.optString("iconUri").takeIf(String::isNotBlank),
                )
            }
        }

        fun encodeTvDevices(devices: List<TvDevice>): String =
            JSONArray().apply {
                devices.forEach { device ->
                    put(
                        JSONObject()
                            .put("name", device.name)
                            .put("host", device.host)
                            .put("port", device.port)
                            .put("certificateFingerprint", device.serverCertificateFingerprint)
                            .put("usesUniqueClientIdentity", device.usesUniqueClientIdentity)
                            .put("platform", device.platform.name)
                            .put("clientKey", device.clientKey)
                            .put("macAddresses", JSONArray(device.macAddresses))
                            .put("isGoogleTv", device.isGoogleTv)
                            .put("streamingPlayer", device.isStreamingPlayer)
                            .put("deviceId", device.deviceId),
                    )
                }
            }.toString()

        fun decodeTvDevices(encoded: String): List<TvDevice> {
            val array = JSONArray(encoded)
            return List(array.length()) { index ->
                val item = array.getJSONObject(index)
                TvDevice(
                    name = item.getString("name"),
                    host = item.getString("host"),
                    port = item.optInt("port", TvDevice.REMOTE_PORT),
                    serverCertificateFingerprint = item
                        .optString("certificateFingerprint")
                        .takeIf(String::isNotBlank),
                    usesUniqueClientIdentity = item.optBoolean("usesUniqueClientIdentity", false),
                    platform = TvPlatform.entries.firstOrNull { it.name == item.optString("platform") }
                        ?: TvPlatform.ANDROID_TV,
                    clientKey = item.optString("clientKey").takeIf(String::isNotBlank),
                    macAddresses = item.optJSONArray("macAddresses")?.let { macs ->
                        List(macs.length()) { macs.optString(it) }.filter(String::isNotBlank)
                    }.orEmpty(),
                    isGoogleTv = if (item.has("isGoogleTv")) item.optBoolean("isGoogleTv") else null,
                    isStreamingPlayer = item.optBoolean("streamingPlayer", false),
                    deviceId = item.optString("deviceId").takeIf(String::isNotBlank),
                )
            }
        }
    }
}
