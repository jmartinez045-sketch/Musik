package com.kronometro.musik.jam

import kotlinx.serialization.Serializable

enum class JamMode(val wireValue: String, val label: String, val shortDesc: String) {
    SPEAKER(
        wireValue = "speaker",
        label = "Modo Altavoz",
        shortDesc = "Todos los móviles suenan al unísono como un solo equipo de audio."
    ),
    SHARED_PLAYLIST(
        wireValue = "shared_playlist",
        label = "Playlist Compartida",
        shortDesc = "Escuchad la misma cola y controlad Play/Pause o añadid temas entre todos."
    );

    companion object {
        fun fromWire(value: String?): JamMode =
            entries.find { it.wireValue == value } ?: SPEAKER
    }
}

@Serializable
data class JamPeerInfo(
    val id: String,
    val deviceName: String,
    val userName: String,
    val rttMs: Long = 0L,
    val isHost: Boolean = false
)

@Serializable
data class JamQueueItem(
    val songId: Int,
    val title: String,
    val artist: String = "",
    val urlStream: String = "",
    val tienePortada: Boolean = false,
    val urlPortada: String? = null,
    val addedBy: String = ""
)

@Serializable
data class JamWireMessage(
    val type: String,
    val jamMode: String? = null,
    val deviceName: String? = null,
    val userName: String? = null,
    val clientId: String? = null,
    val hostName: String? = null,
    val clientSendMs: Long? = null,
    val hostRecvMs: Long? = null,
    val hostSendMs: Long? = null,
    val rttMs: Long? = null,
    val songId: Int? = null,
    val songTitle: String? = null,
    val songArtist: String? = null,
    val songUrlStream: String? = null,
    val songTienePortada: Boolean? = null,
    val songUrlPortada: String? = null,
    val isPlaying: Boolean? = null,
    val positionMs: Long? = null,
    val referenceHostTimeMs: Long? = null,
    val targetPositionMs: Long? = null,
    val queueIndex: Int? = null,
    val queue: List<JamQueueItem>? = null,
    val peers: List<JamPeerInfo>? = null
)

object JamMessageTypes {
    const val HELLO = "hello"
    const val WELCOME = "welcome"
    const val PING = "ping"
    const val PONG = "pong"
    const val STATE = "state"
    const val PEERS = "peers"
    const val BYE = "bye"

    // Órdenes de control de la playlist compartida (cliente -> anfitrión)
    const val CMD_TOGGLE_PLAY = "cmd_toggle_play"
    const val CMD_NEXT = "cmd_next"
    const val CMD_PREV = "cmd_prev"
    const val CMD_SEEK = "cmd_seek"
    const val CMD_ADD_SONG = "cmd_add_song"
    const val CMD_PLAY_INDEX = "cmd_play_index"
}
