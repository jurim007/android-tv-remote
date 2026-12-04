package com.jurim007.androidtvremote.domain

/**
 * A remote layout setting. [perTv] settings are kept separately for each saved TV; the rest,
 * which are about the phone rather than the TV, apply to every TV.
 */
enum class RemoteOption(
    val preferenceKey: String,
    val enabledByDefault: Boolean = true,
    val perTv: Boolean = true,
) {
    VOLUME("show_volume"),
    CHANNEL("show_channel"),
    MUTE("show_mute"),
    SOURCE("show_source"),
    SHORTCUTS("show_shortcuts"),
    NAVIGATION_SELECTOR("show_navigation_mode_selector"),
    TV_TYPE_BADGE("show_tv_type_badge"),
    MICROPHONE("show_microphone"),
    PHONE_VOLUME("phone_controls_tv_volume", enabledByDefault = false),
    VIBRATION("remote_button_vibration", perTv = false),
    ;

    companion object {
        val defaults = entries.filter { it.enabledByDefault }.toSet()
    }
}
