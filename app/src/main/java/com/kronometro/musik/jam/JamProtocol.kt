package com.kronometro.musik.jam

import kotlinx.serialization.Serializable

@Serializable
data class JamPeerInfo(
    val id: String,
    val deviceName: String,
    val userName: String,
    val rttMs: Long = 0L,
    val isHost: Boolean = false
)

@Serializable
data class JamWireMessage(
    val type: String,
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
}
