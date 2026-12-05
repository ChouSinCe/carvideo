package com.chousince.carvideo

import android.content.Context

/** Remembers what was playing, where, and the user's settings between car trips. */
class PlaybackPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("playback", Context.MODE_PRIVATE)

    // --- phone videos ---
    val lastUri: String? get() = prefs.getString(KEY_URI, null)
    val lastPositionMs: Long get() = prefs.getLong(KEY_POS, 0L)

    fun save(uri: String?, positionMs: Long) {
        prefs.edit().putString(KEY_URI, uri).putLong(KEY_POS, positionMs).apply()
    }

    // --- shared ---
    var shuffle: Boolean
        get() = prefs.getBoolean(KEY_SHUFFLE, false)
        set(v) = prefs.edit().putBoolean(KEY_SHUFFLE, v).apply()

    var source: Source
        get() = Source.fromName(prefs.getString(KEY_SOURCE, null))
        set(v) = prefs.edit().putString(KEY_SOURCE, v.name).apply()

    // --- YouTube ---
    fun playlistId(s: Source): String? = prefs.getString("playlist_${s.name}", null) ?: s.defaultPlaylist

    fun setPlaylistId(s: Source, id: String?) {
        prefs.edit().putString("playlist_${s.name}", id).apply()
    }

    fun ytVideoId(s: Source): String? = prefs.getString("yt_vid_${s.name}", null)
    fun ytTime(s: Source): Double = prefs.getFloat("yt_time_${s.name}", 0f).toDouble()

    fun saveYt(s: Source, videoId: String, timeSec: Double) {
        prefs.edit()
            .putString("yt_vid_${s.name}", videoId)
            .putFloat("yt_time_${s.name}", timeSec.toFloat())
            .apply()
    }

    private companion object {
        const val KEY_URI = "last_uri"
        const val KEY_POS = "last_pos"
        const val KEY_SHUFFLE = "shuffle"
        const val KEY_SOURCE = "source"
    }
}
