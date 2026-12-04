package com.jurim007.androidtvremote.domain

/** What a search for a saved TV at a new address found. */
sealed interface RelocationMatch {
    /** Exactly one TV with the same identity answered at another address. */
    data class Found(val device: TvDevice) : RelocationMatch

    /** No TV with the same identity answered. */
    data object NotFound : RelocationMatch

    /** More than one address claims the same identity; don't guess. */
    data object Ambiguous : RelocationMatch
}

/**
 * Finds [saved] among TVs discovered on the network after its address stopped answering.
 *
 * A candidate matches only when it is the same platform and reports the same stable identifier
 * (certificate fingerprint, UUID, UDN or serial). Names are never compared, so a different TV
 * with the same name is never picked. The result keeps everything about [saved] and changes
 * only its address.
 */
fun findRelocatedTv(saved: TvDevice, candidates: List<TvDevice>): RelocationMatch {
    val identity = saved.stableId ?: return RelocationMatch.NotFound
    val matches = candidates
        .filter { it.platform == saved.platform && it.stableId == identity && it.host != saved.host }
        .distinctBy { it.host }
    return when (matches.size) {
        0 -> RelocationMatch.NotFound
        1 -> {
            val found = matches.single()
            // Android TV advertises its remote port; the other platforms use fixed ports.
            val port = if (saved.platform == TvPlatform.ANDROID_TV) found.port else saved.port
            RelocationMatch.Found(saved.copy(host = found.host, port = port))
        }
        else -> RelocationMatch.Ambiguous
    }
}
