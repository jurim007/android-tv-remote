package com.jurim007.androidtvremote.domain

/**
 * A known TV app with its bundled logo and its IDs on each platform.
 *
 * IDs are only listed when they are verified. Apps reported by a connected webOS, Samsung or
 * Roku TV are also matched by title, so a missing ID still gets the right logo and shortcut.
 */
internal class TvCatalogApp(
    val name: String,
    val iconAsset: String,
    android: List<String> = emptyList(),
    webOs: List<String> = emptyList(),
    samsung: List<String> = emptyList(),
    roku: List<String> = emptyList(),
    val aliases: List<String> = emptyList(),
) {
    /** The app's IDs on each platform. */
    val ids: Map<TvPlatform, List<String>> = mapOf(
        TvPlatform.ANDROID_TV to android,
        TvPlatform.WEBOS to webOs,
        TvPlatform.SAMSUNG to samsung,
        TvPlatform.ROKU to roku,
    )

    fun ids(platform: TvPlatform): List<String> = ids.getValue(platform)

    val allIds: List<String>
        get() = ids.values.flatten()
}

internal object TvAppCatalog {
    val apps = listOf(
        TvCatalogApp(
            "Apple TV", "appletv.svg",
            android = listOf("com.apple.atve.androidtv.appletv"),
            webOs = listOf("com.apple.appletv"),
            aliases = listOf("Apple TV+"),
        ),
        TvCatalogApp(
            "CloudStream", "cloudstream.svg",
            android = listOf(
                "com.lagradost.cloudstream3",
                "com.lagradost.cloudstream3.debug",
                "com.lagradost.cloudstream3.prerelease",
            ),
        ),
        TvCatalogApp("Crunchyroll", "crunchyroll.svg", android = listOf("com.crunchyroll.crunchyroid")),
        TvCatalogApp("DAZN", "dazn.svg", android = listOf("com.dazn")),
        TvCatalogApp(
            "Disney+", "disneyplus.svg",
            android = listOf("com.disney.disneyplus"),
            webOs = listOf("com.disney.disneyplus-prod"),
        ),
        TvCatalogApp("ESPN", "espn.svg", android = listOf("com.espn.score_center")),
        TvCatalogApp("Fubo", "fubo.svg", android = listOf("com.fubo.firetv"), aliases = listOf("fuboTV")),
        TvCatalogApp("HBO GO", "hbo.svg", android = listOf("eu.hbogo.androidtv.production", "com.hbo.hbonow")),
        TvCatalogApp("HBO Max", "hbomax.svg", android = listOf("com.wbd.stream", "com.hbo.hbomax"), aliases = listOf("Max")),
        TvCatalogApp(
            "Hulu", "hulu.svg",
            android = listOf("com.hulu.livingroomplus", "com.hulu.plus"),
            webOs = listOf("hulu"),
        ),
        TvCatalogApp("iHeartRadio", "iheartradio.svg", android = listOf("com.clearchannel.iheartradio.controller")),
        TvCatalogApp(
            "Jellyfin", "jellyfin.svg",
            android = listOf("org.jellyfin.androidtv"),
            webOs = listOf("org.jellyfin.webos"),
        ),
        TvCatalogApp("Kick", "kick.svg", android = listOf("com.kick.mobile")),
        TvCatalogApp("Kodi", "kodi.svg", android = listOf("org.xbmc.kodi")),
        TvCatalogApp(
            "Netflix", "netflix.svg",
            android = listOf("com.netflix.ninja"),
            webOs = listOf("netflix"),
            roku = listOf("12"),
        ),
        TvCatalogApp("Paramount+", "paramountplus.svg", android = listOf("com.cbs.ott", "com.cbs.ca")),
        TvCatalogApp("Peacock", "peacock.svg", android = listOf("com.peacocktv.peacockandroid")),
        TvCatalogApp("Plex", "plex.svg", android = listOf("com.plexapp.android"), webOs = listOf("cdp-30")),
        TvCatalogApp("Pluto TV", "plutotv.svg", android = listOf("tv.pluto.android")),
        TvCatalogApp(
            "Prime Video", "primevideo.svg",
            android = listOf("com.amazon.amazonvideo.livingroom"),
            webOs = listOf("amazon"),
            roku = listOf("13"),
            aliases = listOf("Amazon Prime Video", "Amazon Prime", "Amazon Video on Demand"),
        ),
        TvCatalogApp(
            "Rakuten TV", "rakutentv.svg",
            android = listOf("tv.wuaki"),
            webOs = listOf("ui30"),
        ),
        TvCatalogApp("The Roku Channel", "roku.svg", aliases = listOf("Roku Channel")),
        TvCatalogApp("Rakuten Viki", "viki.svg", android = listOf("com.viki.android"), aliases = listOf("Viki")),
        TvCatalogApp("Samsung TV Plus", "samsung.svg"),
        TvCatalogApp("SoundCloud", "soundcloud.svg", android = listOf("com.soundcloud.android")),
        TvCatalogApp(
            "Spotify", "spotify.svg",
            android = listOf("com.spotify.tv.android", "com.spotify.music"),
            webOs = listOf("spotify-beehive"),
        ),
        TvCatalogApp("Stremio", "stremio.svg", android = listOf("com.stremio.one")),
        TvCatalogApp("Tubi", "tubi.svg", android = listOf("com.tubitv", "com.tubitv.ott")),
        TvCatalogApp("Twitch", "twitch.svg", android = listOf("tv.twitch.android.app", "tv.twitch.android.viewer")),
        TvCatalogApp("Vimeo", "vimeo.svg", android = listOf("com.vimeo.android.videoapp")),
        TvCatalogApp(
            "YouTube", "youtube.svg",
            android = listOf("com.google.android.youtube.tv"),
            webOs = listOf("youtube.leanback.v4"),
        ),
        TvCatalogApp(
            "YouTube Music", "youtubemusic.svg",
            android = listOf("com.google.android.youtube.tvmusic", "com.google.android.apps.youtube.music"),
        ),
    ) + systemApps()

    private val byId: Map<String, TvCatalogApp> = buildMap {
        apps.forEach { app -> app.allIds.forEach { put(it, app) } }
    }

    private val byTitle: Map<String, TvCatalogApp> = buildMap {
        apps.forEach { app -> (listOf(app.name) + app.aliases).forEach { put(normalizeTitle(it), app) } }
    }

    fun forId(id: String): TvCatalogApp? = byId[id]

    fun forTitle(title: String): TvCatalogApp? = byTitle[normalizeTitle(title)]

    /** Finds the catalog entry for an app by its ID, falling back to an exact title match. */
    fun match(id: String, title: String?): TvCatalogApp? = forId(id) ?: title?.let(::forTitle)

    /**
     * Resolves a shortcut ID to the app to launch on a [platform] TV. IDs saved for another
     * platform are translated, and the TV's installed apps are preferred when known.
     */
    fun resolveId(platform: TvPlatform, id: String, installed: List<TvInstalledApp>?): String {
        if (installed?.any { it.id == id } == true) return id
        val app = forId(id) ?: return id
        installed?.firstOrNull { it.id in app.ids(platform) || forTitle(it.title) === app }?.let { return it.id }
        return app.ids(platform).firstOrNull() ?: id
    }

    /** Converts a shortcut to [platform], or null when its app has no known ID there. */
    fun translate(shortcut: TvAppShortcut, platform: TvPlatform): TvAppShortcut? {
        val app = forId(shortcut.packageName) ?: return null
        if (shortcut.packageName in app.ids(platform)) return shortcut
        val id = app.ids(platform).firstOrNull() ?: return null
        return shortcut.copy(packageName = id)
    }

    /**
     * The default shortcuts for a TV. Android TV can't list its apps, so it uses fixed defaults;
     * other TVs get shortcuts for the apps they report.
     */
    fun defaultShortcuts(platform: TvPlatform, installed: List<TvInstalledApp>?): List<TvAppShortcut> {
        val fallback = fallbackShortcuts(platform)
        if (platform == TvPlatform.ANDROID_TV || installed.isNullOrEmpty()) return fallback
        val detected = DEFAULT_PRIORITY.mapNotNull { name ->
            val app = apps.first { it.name == name }
            installed.firstOrNull { it.id in app.ids(platform) || forTitle(it.title) === app }
                ?.let { TvAppShortcut(app.name, it.id) }
        }.distinctBy { it.packageName }.take(DEFAULT_SHORTCUT_COUNT)
        return detected.ifEmpty { fallback }
    }

    /** Defaults used before a TV reports its apps, built only from verified IDs. */
    private fun fallbackShortcuts(platform: TvPlatform): List<TvAppShortcut> = when (platform) {
        TvPlatform.ANDROID_TV -> defaultTvShortcuts
        TvPlatform.WEBOS -> defaultWebOsShortcuts
        TvPlatform.SAMSUNG, TvPlatform.ROKU -> DEFAULT_PRIORITY.mapNotNull { name ->
            apps.first { it.name == name }.ids(platform).firstOrNull()?.let { TvAppShortcut(name, it) }
        }.take(DEFAULT_SHORTCUT_COUNT)
    }

    /** Built-in TV apps and inputs, which have no Android TV package. */
    private fun systemApps(): List<TvCatalogApp> = listOf(
        TvCatalogApp("Web Browser", "browser.svg", webOs = listOf("com.webos.app.browser")),
        TvCatalogApp("Media Player", "mediaplayer.svg", webOs = listOf("com.webos.app.mediadiscovery")),
        TvCatalogApp("Music", "music.svg", webOs = listOf("com.webos.app.totalmusic")),
        TvCatalogApp(
            "Home Hub", "homehub.svg", webOs = listOf("com.webos.app.homeconnect"),
            aliases = listOf("Home Dashboard"),
        ),
        TvCatalogApp(
            "Apps", "webosapps.svg", webOs = listOf("com.webos.app.discovery"),
            aliases = listOf("LG Content Store"),
        ),
        TvCatalogApp("Home Office", "homeoffice.svg", webOs = listOf("com.webos.app.homeoffice")),
        TvCatalogApp(
            "Live TV", "livetv.svg",
            webOs = listOf("com.webos.app.livetv"),
            roku = listOf(ROKU_ANTENNA_INPUT),
            aliases = listOf("Antenna TV"),
        ),
    ) + (1..4).map { port ->
        TvCatalogApp(
            "HDMI $port", "input.svg",
            webOs = listOf("com.webos.app.hdmi$port"),
            roku = listOf("${ROKU_INPUT_PREFIX}hdmi$port"),
        )
    }

    fun normalizeTitle(title: String): String =
        title.lowercase().replace("+", "plus").filter(Char::isLetterOrDigit)

    /** Roku TVs list their inputs as apps with these IDs; users can rename them. */
    const val ROKU_INPUT_PREFIX = "tvinput."
    const val ROKU_ANTENNA_INPUT = "tvinput.dtv"

    private const val DEFAULT_SHORTCUT_COUNT = 4

    /** Apps tried in order when picking a TV's default shortcuts. */
    private val DEFAULT_PRIORITY = listOf(
        "YouTube", "Netflix", "Prime Video", "Disney+", "Apple TV", "HBO Max", "Hulu", "Spotify",
        "Plex", "Twitch", "Paramount+", "Peacock", "Rakuten TV", "Crunchyroll", "Tubi", "Pluto TV", "YouTube Music",
    )
}
