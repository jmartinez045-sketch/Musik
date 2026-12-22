package com.kronometro.musik.ui.navigation

object MusikRoutes {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val LIBRARY = "library"
    const val PLAYLISTS = "playlists"
    const val JAM = "jam"
    const val STATS = "stats"
    const val YOUTUBE = "youtube"
    const val SETTINGS = "settings"
    const val SONG_DETAIL = "song_detail/{songId}"

    fun songDetail(songId: Int): String = "song_detail/$songId"
}
