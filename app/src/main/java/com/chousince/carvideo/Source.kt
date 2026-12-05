package com.chousince.carvideo

/** Where the car is playing from: the phone's own videos, or a YouTube chart playlist. */
enum class Source(val label: String, val defaultPlaylist: String?) {
    LOCAL("My videos", null),
    // YouTube Music Global Charts: "Top 100 Music Videos Global"
    ENGLISH("English hits", "PL4fGSI1pDJn5kI81J1fYWK5eZRl1zJ5kM"),
    // Global Music Charts: "Taiwan TOP 100 Songs" (updated weekly)
    CHINESE("Chinese hits", "PLMmVJHHEJ42872aUJ0-jagPd5x5Kt45GV"),
    // YouTube Music Global Charts: "Top 100 Songs South Korea"
    KPOP("K-pop hits", "PL4fGSI1pDJn6jXS_Tv_N9B8Z0HTRVJE0m");

    val isYouTube get() = this != LOCAL

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: LOCAL

        /** Accepts a playlist ID or any YouTube URL containing list=... */
        fun parsePlaylistId(input: String): String? {
            val text = input.trim()
            Regex("[?&]list=([A-Za-z0-9_-]+)").find(text)?.let { return it.groupValues[1] }
            return text.takeIf { it.matches(Regex("[A-Za-z0-9_-]{10,}")) }
        }
    }
}
