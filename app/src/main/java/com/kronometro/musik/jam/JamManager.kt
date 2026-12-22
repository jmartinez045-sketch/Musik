package com.kronometro.musik.jam

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import com.kronometro.musik.data.local.SongEntity
import com.kronometro.musik.player.PlayerController
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class JamRole {
    NONE,
    HOST,
    CLIENT
}

data class DiscoveredJam(
    val serviceName: String,
    val displayName: String,
    val hostIp: String,
    val port: Int,
    val mode: JamMode = JamMode.SPEAKER
)

data class JamUiState(
    val role: JamRole = JamRole.NONE,
    val mode: JamMode = JamMode.SPEAKER,
    val hostName: String = "",
    val hostAddress: String = "",
    val discoveredJams: List<DiscoveredJam> = emptyList(),
    val isDiscovering: Boolean = false,
    val isConnecting: Boolean = false,
    val peers: List<JamPeerInfo> = emptyList(),
    val sharedQueue: List<JamQueueItem> = emptyList(),
    val currentQueueIndex: Int = 0,
    val clockOffsetMs: Long = 0L,
    val rttMs: Long = 0L,
    val jitterMs: Long = 0L,
    val lastDriftMs: Long = 0L,
    val autoLatencyMs: Long = DEFAULT_AUTO_SEEK_LATENCY_MS,
    val manualOffsetMs: Long = 0L,
    val syncStatus: String = "",
    val errorMessage: String? = null
) {
    companion object {
        const val DEFAULT_AUTO_SEEK_LATENCY_MS = 75L
    }
}

class JamManager(
    private val context: Context,
    private val playerController: PlayerController,
    private var songLookup: (Int) -> SongEntity? = { null }
) {
    fun setSongLookup(lookup: (Int) -> SongEntity?) {
        songLookup = lookup
    }

    companion object {
        const val DEFAULT_PORT = 47832
        private const val SERVICE_TYPE = "_musikjam._tcp."

        // Tolerancias del modo Altavoz (unísono)
        private const val SPEAKER_DEADBAND_MS = 18L
        private const val SPEAKER_HARD_SEEK_THRESHOLD_MS = 180L
        private const val SPEAKER_HARD_SEEK_COOLDOWN_MS = 1400L
        private const val SPEAKER_SYNC_LOOP_MS = 140L
        private const val SPEAKER_HEARTBEAT_MS = 850L

        // Tolerancias de la playlist compartida (sin alterar la velocidad)
        private const val SHARED_HARD_SEEK_THRESHOLD_MS = 1200L
        private const val SHARED_SYNC_LOOP_MS = 500L
        private const val SHARED_HEARTBEAT_MS = 1800L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    private val _state = MutableStateFlow(JamUiState())
    val state: StateFlow<JamUiState> = _state.asStateFlow()

    private val nsdManager: NsdManager? =
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private var multicastLock: WifiManager.MulticastLock? = null

    // Búsqueda de Jams en la red local
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private val resolveMutex = Mutex()

    // Estado del anfitrión
    private var serverSocket: ServerSocket? = null
    private var hostAcceptJob: Job? = null
    private var hostHeartbeatJob: Job? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private val clients = ConcurrentHashMap<String, ConnectedClient>()
    private val songAddedBy = ConcurrentHashMap<Int, String>()

    // Estado del cliente
    private var clientSocket: Socket? = null
    private var clientWriter: BufferedWriter? = null
    private val clientWriteMutex = Mutex()
    private var clientReadJob: Job? = null
    private var clientPingJob: Job? = null
    private var clientSyncJob: Job? = null
    private var localUserName: String = "Invitado"

    private data class ClockSample(val offsetMs: Long, val rttMs: Long)
    private val clockSamples = ArrayDeque<ClockSample>(14)
    private var latestHostState: JamWireMessage? = null
    private var lastClientRttMs: Long = 0L

    // Autocalibración y precarga (cliente)
    private var pendingPrepareSongId: Int? = null
    private var pendingPrepareStartMs: Long = 0L
    private var lastHardSeekAtMs: Long = 0L
    private var awaitingCalibrationAfterSeek: Boolean = false
    private var autoSeekLatencyMs: Long = JamUiState.DEFAULT_AUTO_SEEK_LATENCY_MS

    private data class ConnectedClient(
        val id: String,
        val socket: Socket,
        val writer: BufferedWriter,
        val writeMutex: Mutex = Mutex(),
        var deviceName: String,
        var userName: String,
        var rttMs: Long = 0L
    )

    init {
        playerController.onHostPlayerChanged = {
            if (_state.value.role == JamRole.HOST) {
                broadcastCurrentHostState()
            }
        }
    }

    fun startDiscovery() {
        if (_state.value.isDiscovering || nsdManager == null) return
        acquireMulticastLock()
        _state.update { it.copy(isDiscovering = true, errorMessage = null) }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}

            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType != SERVICE_TYPE) return
                scope.launch(Dispatchers.IO) {
                    resolveServiceSafe(service)
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                _state.update { current ->
                    current.copy(
                        discoveredJams = current.discoveredJams.filterNot {
                            it.serviceName == service.serviceName
                        }
                    )
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                _state.update { it.copy(isDiscovering = false) }
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _state.update {
                    it.copy(
                        isDiscovering = false,
                        errorMessage = "No se pudo buscar Jams en Wi-Fi (código $errorCode)."
                    )
                }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                _state.update { it.copy(isDiscovering = false) }
            }
        }

        discoveryListener = listener
        runCatching {
            nsdManager?.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure { err ->
            discoveryListener = null
            _state.update {
                it.copy(isDiscovering = false, errorMessage = err.message ?: "Error al buscar en Wi-Fi.")
            }
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        runCatching {
            nsdManager?.stopServiceDiscovery(listener)
        }
        if (_state.value.role == JamRole.NONE) {
            releaseMulticastLock()
        }
        _state.update { it.copy(isDiscovering = false) }
    }

    private suspend fun resolveServiceSafe(serviceInfo: NsdServiceInfo) {
        val manager = nsdManager ?: return
        resolveMutex.withLock {
            runCatching {
                val resolved = suspendCancellableCoroutine<NsdServiceInfo?> { cont ->
                    @Suppress("DEPRECATION")
                    manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                            if (cont.isActive) cont.resume(null) {}
                        }

                        override fun onServiceResolved(info: NsdServiceInfo) {
                            if (cont.isActive) cont.resume(info) {}
                        }
                    })
                }
                if (resolved != null) {
                    @Suppress("DEPRECATION")
                    val hostIp = resolved.host?.hostAddress ?: return@withLock
                    val port = resolved.port
                    val myIp = getLocalWifiIpAddress()
                    if (_state.value.role == JamRole.HOST && hostIp == myIp && port == serverSocket?.localPort) {
                        return@withLock
                    }
                    val rawName = resolved.serviceName
                    val mode = if (rawName.startsWith("MusikShare-")) JamMode.SHARED_PLAYLIST else JamMode.SPEAKER
                    val cleanName = rawName
                        .removePrefix("MusikShare-")
                        .removePrefix("Musik-")
                        .ifBlank { rawName }
                    val item = DiscoveredJam(
                        serviceName = rawName,
                        displayName = cleanName,
                        hostIp = hostIp,
                        port = port,
                        mode = mode
                    )
                    _state.update { current ->
                        val updated = current.discoveredJams
                            .filterNot { it.serviceName == item.serviceName || (it.hostIp == item.hostIp && it.port == item.port) } + item
                        current.copy(discoveredJams = updated)
                    }
                }
            }
        }
    }

    fun startHosting(userName: String, mode: JamMode = JamMode.SPEAKER) {
        if (_state.value.role != JamRole.NONE) stopJam()
        stopDiscovery()
        acquireMulticastLock()
        localUserName = userName.ifBlank { "Host" }

        val deviceName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android"
        val hostLabel = if (userName.isNotBlank()) "$userName ($deviceName)" else deviceName

        scope.launch(Dispatchers.IO) {
            val boundSocket = runCatching { ServerSocket(DEFAULT_PORT) }
                .getOrElse { runCatching { ServerSocket(0) }.getOrNull() }

            if (boundSocket == null) {
                withContext(Dispatchers.Main) {
                    _state.update { it.copy(errorMessage = "No se pudo abrir el puerto para la Jam.") }
                }
                return@launch
            }

            serverSocket = boundSocket
            val port = boundSocket.localPort
            val ip = getLocalWifiIpAddress() ?: "127.0.0.1"
            val hostPeer = JamPeerInfo(
                id = "host",
                deviceName = deviceName,
                userName = userName.ifBlank { "Host" },
                rttMs = 0L,
                isHost = true
            )

            withContext(Dispatchers.Main) {
                val queueItems = buildHostQueueItems()
                val queueIdx = playerController.getCurrentQueueIndex()
                _state.update {
                    it.copy(
                        role = JamRole.HOST,
                        mode = mode,
                        hostName = hostLabel,
                        hostAddress = "$ip:$port",
                        peers = listOf(hostPeer),
                        sharedQueue = queueItems,
                        currentQueueIndex = queueIdx,
                        syncStatus = if (mode == JamMode.SPEAKER) {
                            "Esperando altavoces..."
                        } else {
                            "Playlist compartida lista"
                        },
                        errorMessage = null
                    )
                }
            }

            registerNsdService(hostLabel, port, mode)

            hostAcceptJob = scope.launch(Dispatchers.IO) {
                while (isActive && !boundSocket.isClosed) {
                    val socket = runCatching { boundSocket.accept() }.getOrNull() ?: break
                    handleNewClientSocket(socket)
                }
            }

            hostHeartbeatJob = scope.launch(Dispatchers.IO) {
                while (isActive && _state.value.role == JamRole.HOST) {
                    val interval = if (_state.value.mode == JamMode.SPEAKER) {
                        SPEAKER_HEARTBEAT_MS
                    } else {
                        SHARED_HEARTBEAT_MS
                    }
                    delay(interval)
                    if (clients.isNotEmpty()) {
                        broadcastCurrentHostState()
                    }
                }
            }
        }
    }

    fun switchHostMode(newMode: JamMode) {
        if (_state.value.role != JamRole.HOST || _state.value.mode == newMode) return
        _state.update {
            it.copy(
                mode = newMode,
                syncStatus = if (clients.isEmpty()) {
                    if (newMode == JamMode.SPEAKER) "Esperando altavoces..." else "Playlist compartida lista"
                } else {
                    if (newMode == JamMode.SPEAKER) "${clients.size} altavoz(es) en unísono" else "${clients.size} conectado(s) • Control compartido"
                }
            )
        }
        broadcastCurrentHostState()
    }

    private fun registerNsdService(hostLabel: String, port: Int, mode: JamMode) {
        val manager = nsdManager ?: return
        val prefix = if (mode == JamMode.SHARED_PLAYLIST) "MusikShare-" else "Musik-"
        val safeName = "$prefix${hostLabel.replace(Regex("[^A-Za-z0-9 _-]"), "").take(24)}"
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = safeName
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        runCatching {
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun handleNewClientSocket(socket: Socket) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                socket.tcpNoDelay = true
                socket.soTimeout = 0
                val clientId = UUID.randomUUID().toString().take(8)
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                val client = ConnectedClient(
                    id = clientId,
                    socket = socket,
                    writer = writer,
                    deviceName = "Altavoz",
                    userName = "Invitado"
                )
                clients[clientId] = client

                while (isActive && !socket.isClosed) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) continue
                    val msg = runCatching { json.decodeFromString<JamWireMessage>(line) }.getOrNull() ?: continue
                    processHostIncoming(client, msg)
                }
            }
            val removed = clients.entries.find { it.value.socket == socket }?.key
            if (removed != null) {
                clients.remove(removed)
                broadcastPeers()
            }
            runCatching { socket.close() }
        }
    }

    private suspend fun processHostIncoming(client: ConnectedClient, msg: JamWireMessage) {
        when (msg.type) {
            JamMessageTypes.HELLO -> {
                client.deviceName = msg.deviceName?.ifBlank { "Altavoz" } ?: "Altavoz"
                client.userName = msg.userName?.ifBlank { "Invitado" } ?: "Invitado"
                sendToClient(
                    client,
                    JamWireMessage(
                        type = JamMessageTypes.WELCOME,
                        jamMode = _state.value.mode.wireValue,
                        clientId = client.id,
                        hostName = _state.value.hostName
                    )
                )
                broadcastPeers()
                buildHostStateMessage()?.let { sendToClient(client, it) }
            }
            JamMessageTypes.PING -> {
                val recvMs = SystemClock.elapsedRealtime()
                msg.rttMs?.let { reportedRtt ->
                    if (reportedRtt >= 0) {
                        client.rttMs = reportedRtt
                        refreshHostPeerList()
                    }
                }
                val sendMs = SystemClock.elapsedRealtime()
                sendToClient(
                    client,
                    JamWireMessage(
                        type = JamMessageTypes.PONG,
                        clientSendMs = msg.clientSendMs,
                        hostRecvMs = recvMs,
                        hostSendMs = sendMs
                    )
                )
            }
            JamMessageTypes.BYE -> {
                clients.remove(client.id)
                runCatching { client.socket.close() }
                broadcastPeers()
            }
            JamMessageTypes.CMD_TOGGLE_PLAY -> {
                if (_state.value.mode == JamMode.SHARED_PLAYLIST) {
                    withContext(Dispatchers.Main.immediate) {
                        playerController.togglePlayPause()
                    }
                    broadcastCurrentHostState()
                }
            }
            JamMessageTypes.CMD_NEXT -> {
                if (_state.value.mode == JamMode.SHARED_PLAYLIST) {
                    withContext(Dispatchers.Main.immediate) {
                        playerController.skipNext()
                    }
                    broadcastCurrentHostState()
                }
            }
            JamMessageTypes.CMD_PREV -> {
                if (_state.value.mode == JamMode.SHARED_PLAYLIST) {
                    withContext(Dispatchers.Main.immediate) {
                        playerController.skipPrevious()
                    }
                    broadcastCurrentHostState()
                }
            }
            JamMessageTypes.CMD_SEEK -> {
                if (_state.value.mode == JamMode.SHARED_PLAYLIST) {
                    val pos = msg.targetPositionMs ?: return
                    withContext(Dispatchers.Main.immediate) {
                        playerController.seekTo(pos)
                    }
                    broadcastCurrentHostState()
                }
            }
            JamMessageTypes.CMD_ADD_SONG -> {
                if (_state.value.mode == JamMode.SHARED_PLAYLIST) {
                    val songId = msg.songId ?: return
                    val addedByName = msg.userName ?: client.userName
                    val song = songLookup(songId) ?: SongEntity(
                        id = songId,
                        titulo = msg.songTitle ?: "Canción #$songId",
                        artista = msg.songArtist ?: "",
                        archivoNombre = "",
                        formato = "mp3",
                        tamanoBytes = 0L,
                        tienePortada = msg.songTienePortada == true,
                        esFavorita = false,
                        urlStream = msg.songUrlStream ?: "/musik/api.php?accion=stream&id=$songId",
                        urlDescarga = "/musik/api.php?accion=descargar&id=$songId",
                        urlPortada = msg.songUrlPortada
                    )
                    songAddedBy[song.id] = addedByName
                    withContext(Dispatchers.Main.immediate) {
                        playerController.appendSongToQueue(song)
                    }
                    broadcastCurrentHostState()
                }
            }
            JamMessageTypes.CMD_PLAY_INDEX -> {
                if (_state.value.mode == JamMode.SHARED_PLAYLIST) {
                    val idx = msg.queueIndex ?: return
                    withContext(Dispatchers.Main.immediate) {
                        playerController.playQueueIndex(idx)
                    }
                    broadcastCurrentHostState()
                }
            }
        }
    }

    private suspend fun sendToClient(client: ConnectedClient, msg: JamWireMessage) {
        val text = json.encodeToString(msg)
        client.writeMutex.withLock {
            runCatching {
                client.writer.write(text)
                client.writer.newLine()
                client.writer.flush()
            }.onFailure {
                clients.remove(client.id)
                runCatching { client.socket.close() }
            }
        }
    }

    private fun buildHostPeersList(): List<JamPeerInfo> {
        val hostPeer = JamPeerInfo(
            id = "host",
            deviceName = Build.MODEL ?: "Host",
            userName = _state.value.hostName,
            rttMs = 0L,
            isHost = true
        )
        val clientPeers = clients.values.map {
            JamPeerInfo(
                id = it.id,
                deviceName = it.deviceName,
                userName = it.userName,
                rttMs = it.rttMs,
                isHost = false
            )
        }
        return listOf(hostPeer) + clientPeers
    }

    private fun refreshHostPeerList() {
        val peers = buildHostPeersList()
        _state.update {
            val count = peers.size - 1
            val statusText = when {
                count == 0 && it.mode == JamMode.SPEAKER -> "Esperando altavoces..."
                count == 0 -> "Playlist compartida lista"
                it.mode == JamMode.SPEAKER -> "$count altavoz(es) en unísono"
                else -> "$count conectado(s) • Control compartido"
            }
            it.copy(peers = peers, syncStatus = statusText)
        }
    }

    private fun broadcastPeers() {
        val peers = buildHostPeersList()
        refreshHostPeerList()
        val msg = JamWireMessage(type = JamMessageTypes.PEERS, peers = peers)
        scope.launch(Dispatchers.IO) {
            clients.values.forEach { client ->
                sendToClient(client, msg)
            }
        }
    }

    private fun buildHostQueueItems(): List<JamQueueItem> {
        return playerController.getQueueSongs().map { song ->
            JamQueueItem(
                songId = song.id,
                title = song.titulo,
                artist = song.artista,
                urlStream = song.urlStream,
                tienePortada = song.tienePortada,
                urlPortada = song.urlPortada,
                addedBy = songAddedBy[song.id] ?: localUserName
            )
        }
    }

    private suspend fun buildHostStateMessage(): JamWireMessage? = withContext(Dispatchers.Main.immediate) {
        val mode = _state.value.mode
        val queueItems = buildHostQueueItems()
        val queueIdx = playerController.getCurrentQueueIndex()
        _state.update { it.copy(sharedQueue = queueItems, currentQueueIndex = queueIdx) }

        val song = playerController.getCurrentSongEntity()
        val posMs = playerController.getRawPositionMs()
        val isPlaying = playerController.isPlayWhenReady()
        val nowMs = SystemClock.elapsedRealtime()

        if (song == null && mode == JamMode.SPEAKER) return@withContext null

        JamWireMessage(
            type = JamMessageTypes.STATE,
            jamMode = mode.wireValue,
            songId = song?.id,
            songTitle = song?.titulo,
            songArtist = song?.artista,
            songUrlStream = song?.urlStream,
            songTienePortada = song?.tienePortada,
            songUrlPortada = song?.urlPortada,
            isPlaying = isPlaying,
            positionMs = posMs,
            referenceHostTimeMs = nowMs,
            queueIndex = queueIdx,
            queue = queueItems
        )
    }

    private fun broadcastCurrentHostState() {
        if (_state.value.role != JamRole.HOST) return
        scope.launch(Dispatchers.IO) {
            val msg = buildHostStateMessage() ?: return@launch
            if (clients.isEmpty()) return@launch
            clients.values.forEach { client ->
                sendToClient(client, msg)
            }
        }
    }

    fun joinJam(hostIp: String, port: Int, userName: String) {
        if (_state.value.role != JamRole.NONE) stopJam()
        stopDiscovery()
        localUserName = userName.ifBlank { "Invitado" }

        val cleanIp = hostIp.trim()
        if (cleanIp.isBlank() || port !in 1..65535) {
            _state.update { it.copy(errorMessage = "IP o puerto no válido.") }
            return
        }

        _state.update {
            it.copy(
                isConnecting = true,
                errorMessage = null,
                hostAddress = "$cleanIp:$port"
            )
        }

        clockSamples.clear()
        latestHostState = null
        lastClientRttMs = 0L
        pendingPrepareSongId = null
        lastHardSeekAtMs = 0L
        awaitingCalibrationAfterSeek = false
        autoSeekLatencyMs = JamUiState.DEFAULT_AUTO_SEEK_LATENCY_MS

        clientReadJob = scope.launch(Dispatchers.IO) {
            val socket = Socket()
            val connected = runCatching {
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(cleanIp, port), 5_000)
                true
            }.getOrElse { false }

            if (!connected) {
                runCatching { socket.close() }
                withContext(Dispatchers.Main) {
                    _state.update {
                        it.copy(
                            isConnecting = false,
                            errorMessage = "No se pudo conectar a $cleanIp:$port"
                        )
                    }
                }
                return@launch
            }

            clientSocket = socket
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
            clientWriter = writer

            withContext(Dispatchers.Main) {
                _state.update {
                    it.copy(
                        role = JamRole.CLIENT,
                        isConnecting = false,
                        autoLatencyMs = autoSeekLatencyMs,
                        syncStatus = "Calibrando reloj Wi-Fi...",
                        errorMessage = null
                    )
                }
            }

            sendFromClient(
                JamWireMessage(
                    type = JamMessageTypes.HELLO,
                    deviceName = Build.MODEL ?: "Android",
                    userName = localUserName
                )
            )

            startClientPingLoop()
            startClientSyncLoop()

            runCatching {
                while (isActive && !socket.isClosed) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) continue
                    val msg = runCatching { json.decodeFromString<JamWireMessage>(line) }.getOrNull() ?: continue
                    processClientIncoming(msg)
                }
            }

            withContext(Dispatchers.Main) {
                if (_state.value.role == JamRole.CLIENT) {
                    stopJam()
                    _state.update { it.copy(errorMessage = "Se cerró la conexión con la Jam.") }
                }
            }
        }
    }

    private fun startClientPingLoop() {
        clientPingJob?.cancel()
        clientPingJob = scope.launch(Dispatchers.IO) {
            // Ráfaga inicial de pings para estimar rápido el desfase de reloj
            repeat(9) {
                if (!isActive) return@launch
                sendFromClient(
                    JamWireMessage(
                        type = JamMessageTypes.PING,
                        clientSendMs = SystemClock.elapsedRealtime(),
                        rttMs = lastClientRttMs
                    )
                )
                delay(90L)
            }
            while (isActive) {
                delay(2_000L)
                sendFromClient(
                    JamWireMessage(
                        type = JamMessageTypes.PING,
                        clientSendMs = SystemClock.elapsedRealtime(),
                        rttMs = lastClientRttMs
                    )
                )
            }
        }
    }

    private fun startClientSyncLoop() {
        clientSyncJob?.cancel()
        clientSyncJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive && _state.value.role == JamRole.CLIENT) {
                val mode = _state.value.mode
                delay(if (mode == JamMode.SPEAKER) SPEAKER_SYNC_LOOP_MS else SHARED_SYNC_LOOP_MS)

                val hostState = latestHostState ?: continue
                val songId = hostState.songId ?: continue
                val isPlaying = hostState.isPlaying == true

                // Modo Altavoz: arrancar cuando termina la precarga
                val pendingId = pendingPrepareSongId
                if (pendingId != null && pendingId == songId) {
                    if (!isPlaying) {
                        if (playerController.isPlayerReady()) {
                            pendingPrepareSongId = null
                            playerController.setPlayWhenReady(false)
                            _state.update { it.copy(lastDriftMs = 0L, syncStatus = "En pausa") }
                        }
                        continue
                    }

                    val timedOut = SystemClock.elapsedRealtime() - pendingPrepareStartMs > 2_500L
                    if (playerController.isPlayerReady() || timedOut) {
                        val calibratedTarget = computeTargetPositionMs(hostState) + autoSeekLatencyMs
                        playerController.seekTo(calibratedTarget)
                        playerController.setPlayWhenReady(true)
                        pendingPrepareSongId = null
                        lastHardSeekAtMs = SystemClock.elapsedRealtime()
                        awaitingCalibrationAfterSeek = true
                        _state.update {
                            it.copy(syncStatus = "Arranque sincronizado (auto +${autoSeekLatencyMs} ms)")
                        }
                    } else {
                        _state.update { it.copy(syncStatus = "Pre-cargando buffer Wi-Fi...") }
                    }
                    continue
                }

                if (!isPlaying) {
                    playerController.setPlaybackSpeed(1.0f)
                    _state.update { it.copy(lastDriftMs = 0L, syncStatus = "En pausa") }
                    continue
                }

                if (!playerController.isPlayerReady() || playerController.getCurrentSongId() != songId) {
                    continue
                }

                val expectedPos = computeTargetPositionMs(hostState)
                val actualPos = playerController.getRawPositionMs()
                val drift = actualPos - expectedPos

                if (mode == JamMode.SHARED_PLAYLIST) {
                    // Playlist compartida: solo se salta si el desfase supera 1,2 s
                    playerController.setPlaybackSpeed(1.0f)
                    val now = SystemClock.elapsedRealtime()
                    if (abs(drift) > SHARED_HARD_SEEK_THRESHOLD_MS && now - lastHardSeekAtMs > 2_500L) {
                        playerController.seekTo(expectedPos)
                        lastHardSeekAtMs = now
                        _state.update {
                            it.copy(lastDriftMs = drift, syncStatus = "Sincronizando cola...")
                        }
                    } else {
                        _state.update {
                            it.copy(lastDriftMs = drift, syncStatus = "Playlist compartida activa")
                        }
                    }
                    continue
                }

                // Modo Altavoz: calibra la latencia del salto y ajusta la velocidad según el desfase
                val now = SystemClock.elapsedRealtime()
                if (awaitingCalibrationAfterSeek && now - lastHardSeekAtMs in 350L..1200L) {
                    awaitingCalibrationAfterSeek = false
                    // Desfase positivo: el cliente va adelantado, se reduce la latencia estimada
                    val updated = (autoSeekLatencyMs - (drift * 0.55).roundToLong()).coerceIn(0L, 350L)
                    autoSeekLatencyMs = updated
                    _state.update { it.copy(autoLatencyMs = updated) }
                }

                // El umbral crece con la variación de la red para no saltar continuamente
                val dynamicHardThreshold = (SPEAKER_HARD_SEEK_THRESHOLD_MS + (_state.value.jitterMs / 2L))
                    .coerceIn(SPEAKER_HARD_SEEK_THRESHOLD_MS, 280L)

                when {
                    abs(drift) > dynamicHardThreshold && now - lastHardSeekAtMs > SPEAKER_HARD_SEEK_COOLDOWN_MS -> {
                        playerController.setPlaybackSpeed(1.0f)
                        playerController.seekTo((expectedPos + autoSeekLatencyMs).coerceAtLeast(0L))
                        lastHardSeekAtMs = now
                        awaitingCalibrationAfterSeek = true
                        _state.update {
                            it.copy(lastDriftMs = drift, syncStatus = "Resincronizando (${drift} ms)")
                        }
                    }
                    abs(drift) > SPEAKER_DEADBAND_MS -> {
                        // Corrección suave mediante la velocidad de reproducción
                        val targetSpeed = (1.0f - (drift / 1100f)).coerceIn(0.92f, 1.08f)
                        playerController.setPlaybackSpeed(targetSpeed)
                        _state.update {
                            it.copy(
                                lastDriftMs = drift,
                                syncStatus = "Alineando (${if (drift >= 0) "+" else ""}$drift ms)"
                            )
                        }
                    }
                    else -> {
                        playerController.setPlaybackSpeed(1.0f)
                        _state.update {
                            it.copy(
                                lastDriftMs = drift,
                                syncStatus = "En unísono (±${abs(drift)} ms)"
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun processClientIncoming(msg: JamWireMessage) {
        when (msg.type) {
            JamMessageTypes.WELCOME -> {
                val mode = JamMode.fromWire(msg.jamMode)
                withContext(Dispatchers.Main) {
                    _state.update {
                        it.copy(
                            mode = mode,
                            hostName = msg.hostName ?: it.hostAddress
                        )
                    }
                }
            }
            JamMessageTypes.PEERS -> {
                withContext(Dispatchers.Main) {
                    _state.update { it.copy(peers = msg.peers ?: emptyList()) }
                }
            }
            JamMessageTypes.PONG -> {
                val t4 = SystemClock.elapsedRealtime()
                val t1 = msg.clientSendMs ?: return
                val t2 = msg.hostRecvMs ?: return
                val t3 = msg.hostSendMs ?: return
                val rtt = ((t4 - t1) - (t3 - t2)).coerceAtLeast(0L)
                val offset = ((t2 - t1) + (t3 - t4)) / 2L
                lastClientRttMs = rtt

                synchronized(clockSamples) {
                    if (clockSamples.size >= 12) clockSamples.removeFirst()
                    clockSamples.addLast(ClockSample(offset, rtt))
                    val best = clockSamples.sortedBy { it.rttMs }.take(4)
                    val sortedOffsets = best.map { it.offsetMs }.sorted()
                    val medianOffset = sortedOffsets[sortedOffsets.size / 2]
                    val jitter = if (best.size >= 2) best.last().rttMs - best.first().rttMs else 0L
                    _state.update {
                        it.copy(
                            clockOffsetMs = medianOffset,
                            rttMs = rtt,
                            jitterMs = jitter
                        )
                    }
                }
            }
            JamMessageTypes.STATE -> {
                latestHostState = msg
                val mode = JamMode.fromWire(msg.jamMode)
                val songId = msg.songId
                val isPlaying = msg.isPlaying == true

                withContext(Dispatchers.Main) {
                    _state.update {
                        it.copy(
                            mode = mode,
                            sharedQueue = msg.queue ?: it.sharedQueue,
                            currentQueueIndex = msg.queueIndex ?: it.currentQueueIndex
                        )
                    }

                    if (songId == null) return@withContext
                    val targetPos = computeTargetPositionMs(msg)
                    val currentId = playerController.getCurrentSongId()

                    if (currentId != songId) {
                        val song = songLookup(songId) ?: SongEntity(
                            id = songId,
                            titulo = msg.songTitle ?: "Canción #$songId",
                            artista = msg.songArtist ?: "",
                            archivoNombre = "",
                            formato = "mp3",
                            tamanoBytes = 0L,
                            tienePortada = msg.songTienePortada == true,
                            esFavorita = false,
                            urlStream = msg.songUrlStream ?: "/musik/api.php?accion=stream&id=$songId",
                            urlDescarga = "/musik/api.php?accion=descargar&id=$songId",
                            urlPortada = msg.songUrlPortada
                        )

                        if (mode == JamMode.SPEAKER) {
                            // Precarga antes de empezar para evitar el retardo del códec y del Wi-Fi
                            pendingPrepareSongId = songId
                            pendingPrepareStartMs = SystemClock.elapsedRealtime()
                            playerController.prepareSingleSongForJam(song, targetPos)
                        } else {
                            pendingPrepareSongId = null
                            playerController.playSingleSongForJam(song, targetPos, isPlaying)
                        }
                    } else if (pendingPrepareSongId == null) {
                        if (playerController.isPlayWhenReady() != isPlaying) {
                            playerController.setPlayWhenReady(isPlaying)
                            if (!isPlaying) {
                                playerController.setPlaybackSpeed(1.0f)
                                playerController.seekTo((msg.positionMs ?: 0L).coerceAtLeast(0L))
                            } else {
                                val compensated = if (mode == JamMode.SPEAKER) {
                                    targetPos + autoSeekLatencyMs
                                } else {
                                    targetPos
                                }
                                playerController.seekTo(compensated)
                                lastHardSeekAtMs = SystemClock.elapsedRealtime()
                                if (mode == JamMode.SPEAKER) {
                                    awaitingCalibrationAfterSeek = true
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Controles de reproducción (anfitrión o cliente)

    fun requestTogglePlayPause() {
        val role = _state.value.role
        val mode = _state.value.mode
        if (role == JamRole.NONE || role == JamRole.HOST) {
            playerController.togglePlayPause()
        } else if (mode == JamMode.SHARED_PLAYLIST) {
            scope.launch(Dispatchers.IO) {
                sendFromClient(JamWireMessage(type = JamMessageTypes.CMD_TOGGLE_PLAY))
            }
        }
    }

    fun requestNext() {
        val role = _state.value.role
        val mode = _state.value.mode
        if (role == JamRole.NONE || role == JamRole.HOST) {
            playerController.skipNext()
        } else if (mode == JamMode.SHARED_PLAYLIST) {
            scope.launch(Dispatchers.IO) {
                sendFromClient(JamWireMessage(type = JamMessageTypes.CMD_NEXT))
            }
        }
    }

    fun requestPrevious() {
        val role = _state.value.role
        val mode = _state.value.mode
        if (role == JamRole.NONE || role == JamRole.HOST) {
            playerController.skipPrevious()
        } else if (mode == JamMode.SHARED_PLAYLIST) {
            scope.launch(Dispatchers.IO) {
                sendFromClient(JamWireMessage(type = JamMessageTypes.CMD_PREV))
            }
        }
    }

    fun requestSeekTo(positionMs: Long) {
        val role = _state.value.role
        val mode = _state.value.mode
        if (role == JamRole.NONE || role == JamRole.HOST) {
            playerController.seekTo(positionMs)
        } else if (mode == JamMode.SHARED_PLAYLIST) {
            scope.launch(Dispatchers.IO) {
                sendFromClient(
                    JamWireMessage(
                        type = JamMessageTypes.CMD_SEEK,
                        targetPositionMs = positionMs.coerceAtLeast(0L)
                    )
                )
            }
        }
    }

    fun requestAddSongToJam(song: SongEntity) {
        val role = _state.value.role
        if (_state.value.mode != JamMode.SHARED_PLAYLIST) return
        if (role == JamRole.HOST) {
            songAddedBy[song.id] = localUserName
            playerController.appendSongToQueue(song)
            broadcastCurrentHostState()
        } else if (role == JamRole.CLIENT) {
            scope.launch(Dispatchers.IO) {
                sendFromClient(
                    JamWireMessage(
                        type = JamMessageTypes.CMD_ADD_SONG,
                        userName = localUserName,
                        songId = song.id,
                        songTitle = song.titulo,
                        songArtist = song.artista,
                        songUrlStream = song.urlStream,
                        songTienePortada = song.tienePortada,
                        songUrlPortada = song.urlPortada
                    )
                )
            }
        }
    }

    fun requestPlayQueueIndex(index: Int) {
        val role = _state.value.role
        if (_state.value.mode != JamMode.SHARED_PLAYLIST) return
        if (role == JamRole.HOST) {
            playerController.playQueueIndex(index)
            broadcastCurrentHostState()
        } else if (role == JamRole.CLIENT) {
            scope.launch(Dispatchers.IO) {
                sendFromClient(
                    JamWireMessage(
                        type = JamMessageTypes.CMD_PLAY_INDEX,
                        queueIndex = index
                    )
                )
            }
        }
    }

    private fun estimatedHostNowMs(): Long =
        SystemClock.elapsedRealtime() + _state.value.clockOffsetMs

    private fun computeTargetPositionMs(hostState: JamWireMessage): Long {
        val basePos = hostState.positionMs ?: 0L
        if (hostState.isPlaying != true) return basePos.coerceAtLeast(0L)
        val refHostTime = hostState.referenceHostTimeMs ?: return basePos.coerceAtLeast(0L)
        val elapsed = (estimatedHostNowMs() - refHostTime).coerceAtLeast(0L)
        return (basePos + elapsed + _state.value.manualOffsetMs).coerceAtLeast(0L)
    }

    private suspend fun sendFromClient(msg: JamWireMessage) {
        val writer = clientWriter ?: return
        val text = json.encodeToString(msg)
        clientWriteMutex.withLock {
            runCatching {
                writer.write(text)
                writer.newLine()
                writer.flush()
            }
        }
    }

    fun setManualOffsetMs(offsetMs: Long) {
        _state.update { it.copy(manualOffsetMs = offsetMs.coerceIn(-300L, 300L)) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun stopJam() {
        val wasClient = _state.value.role == JamRole.CLIENT
        if (wasClient) {
            scope.launch(Dispatchers.IO) {
                runCatching { sendFromClient(JamWireMessage(type = JamMessageTypes.BYE)) }
            }
        }

        hostAcceptJob?.cancel()
        hostAcceptJob = null
        hostHeartbeatJob?.cancel()
        hostHeartbeatJob = null
        registrationListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        registrationListener = null

        clients.values.forEach { client ->
            runCatching { client.socket.close() }
        }
        clients.clear()
        songAddedBy.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null

        clientPingJob?.cancel()
        clientPingJob = null
        clientSyncJob?.cancel()
        clientSyncJob = null
        clientReadJob?.cancel()
        clientReadJob = null
        runCatching { clientSocket?.close() }
        clientSocket = null
        clientWriter = null
        latestHostState = null
        pendingPrepareSongId = null
        awaitingCalibrationAfterSeek = false

        if (wasClient) {
            playerController.setPlaybackSpeed(1.0f)
            playerController.setPlayWhenReady(false)
        }

        if (!_state.value.isDiscovering) {
            releaseMulticastLock()
        }

        _state.update {
            JamUiState(
                discoveredJams = it.discoveredJams,
                isDiscovering = it.isDiscovering,
                manualOffsetMs = it.manualOffsetMs
            )
        }
    }

    private fun acquireMulticastLock() {
        runCatching {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("MusikJamLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
    }

    private fun getLocalWifiIpAddress(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = interfaces.filter { it.isUp && !it.isLoopback }
            val preferred = candidates.sortedByDescending { iface ->
                val name = iface.name.lowercase()
                when {
                    name.startsWith("wlan") || name.startsWith("ap") -> 2
                    else -> 1
                }
            }
            for (iface in preferred) {
                for (addr in iface.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return@runCatching addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }
}
