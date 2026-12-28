package com.zeus.tv.data

import android.content.SharedPreferences

enum class PlaybackBufferMode(
    val preferenceValue: String,
    val minimumBufferMs: Int,
    val maximumBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val label: String,
    val description: String
) {
    NORMAL(
        preferenceValue = "normal",
        minimumBufferMs = 30_000,
        maximumBufferMs = 120_000,
        bufferForPlaybackMs = 1_000,
        bufferForPlaybackAfterRebufferMs = 2_000,
        label = "Normal",
        description = "Equilibra el inicio y la estabilidad de reproducción."
    ),
    SLOW_CONNECTION(
        preferenceValue = "slow_connection",
        minimumBufferMs = 45_000,
        maximumBufferMs = 90_000,
        bufferForPlaybackMs = 3_000,
        bufferForPlaybackAfterRebufferMs = 4_000,
        label = "Conexión lenta",
        description = "Aumenta el búfer para reducir cortes; puede tardar más en iniciar."
    ),
    LOW_MEMORY(
        preferenceValue = "low_memory",
        minimumBufferMs = 10_000,
        maximumBufferMs = 25_000,
        bufferForPlaybackMs = 1_000,
        bufferForPlaybackAfterRebufferMs = 3_000,
        label = "Poca memoria",
        description = "Usa un búfer más corto para limitar el consumo de memoria."
    );

    companion object {
        fun fromPreferenceValue(value: String?): PlaybackBufferMode =
            entries.firstOrNull { it.preferenceValue == value } ?: NORMAL
    }
}

object AppPreferences {
    const val PREFERENCES_NAME = "zeus_tv_settings"
    const val KEY_USER_AGENT = "user_agent"
    const val KEY_APPEARANCE = "appearance"
    const val KEY_SHOW_LIVE_LOGOS = "show_live_logos"
    const val KEY_PLAYBACK_BUFFER_MODE = "playback_buffer_mode"
    const val APPEARANCE_DARK = "dark"
    const val APPEARANCE_LIGHT = "light"
    const val DEFAULT_USER_AGENT = "ZeusTV/1.0 (Android TV)"
    const val DEFAULT_SHOW_LIVE_LOGOS = true
    private const val KEY_HIDDEN_TV_CATEGORIES_PREFIX = "hidden_tv_categories_"

    fun userAgent(preferences: SharedPreferences): String =
        preferences.getString(KEY_USER_AGENT, null)
            ?.replace("\r", "")
            ?.replace("\n", "")
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?: DEFAULT_USER_AGENT

    fun isDarkTheme(preferences: SharedPreferences): Boolean =
        preferences.getString(KEY_APPEARANCE, APPEARANCE_DARK) != APPEARANCE_LIGHT

    fun showLiveLogos(preferences: SharedPreferences): Boolean =
        preferences.getBoolean(KEY_SHOW_LIVE_LOGOS, DEFAULT_SHOW_LIVE_LOGOS)

    fun hiddenTvCategoryIds(preferences: SharedPreferences, profileId: Long): Set<Long> =
        preferences.getStringSet("$KEY_HIDDEN_TV_CATEGORIES_PREFIX$profileId", null)
            .orEmpty()
            .mapNotNull(String::toLongOrNull)
            .toSet()

    fun saveHiddenTvCategoryIds(
        preferences: SharedPreferences,
        profileId: Long,
        categoryIds: Set<Long>
    ) {
        val key = "$KEY_HIDDEN_TV_CATEGORIES_PREFIX$profileId"
        val editor = preferences.edit()
        if (categoryIds.isEmpty()) {
            editor.remove(key)
        } else {
            editor.putStringSet(key, categoryIds.map(Long::toString).toSet())
        }
        editor.apply()
    }

    fun playbackBufferMode(preferences: SharedPreferences): PlaybackBufferMode =
        PlaybackBufferMode.fromPreferenceValue(preferences.getString(KEY_PLAYBACK_BUFFER_MODE, null))
}
