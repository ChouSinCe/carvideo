package com.chousince.carvideo

import android.content.Context

/** Remembers the last video, its position and the shuffle setting between car trips. */
class PlaybackPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("playback", Context.MODE_PRIVATE)

    var lastUri: String?
        get() = prefs.getString(KEY_URI, null)
        set(v) = prefs.edit().putString(KEY_URI, v).apply()

    var lastPositionMs: Long
        get() = prefs.getLong(KEY_POS, 0L)
        set(v) = prefs.edit().putLong(KEY_POS, v).apply()

    var shuffle: Boolean
        get() = prefs.getBoolean(KEY_SHUFFLE, false)
        set(v) = prefs.edit().putBoolean(KEY_SHUFFLE, v).apply()

    fun save(uri: String?, positionMs: Long) {
        prefs.edit().putString(KEY_URI, uri).putLong(KEY_POS, positionMs).apply()
    }

    private companion object {
        const val KEY_URI = "last_uri"
        const val KEY_POS = "last_pos"
        const val KEY_SHUFFLE = "shuffle"
    }
}
