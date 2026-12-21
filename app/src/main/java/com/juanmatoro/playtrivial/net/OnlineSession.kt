package com.juanmatoro.playtrivial.net

import android.content.Context
import com.juanmatoro.playtrivial.data.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale
import kotlin.random.Random

/**
 * Conexión de la partida en red: por la Wi‑Fi local o por internet (ver FirebaseRoom).
 *
 * En la Wi‑Fi:
 * - El anfitrión anuncia la partida con NSD ("Trivial-<código>") y acepta conexiones TCP.
 * - Los invitados buscan la partida por su código y se conectan al anfitrión.
 * - Cada mensaje viaja como 4 bytes de longitud (big-endian) seguidos del JSON en UTF-8.
 *
 * Toda la lógica se ejecuta en el hilo principal; la red va en Dispatchers.IO.
 * El estado se publica con StateFlow para que las pantallas lo pinten.
 */
class OnlineSession private constructor(
    context: Context,
    val isHost: Boolean,
    code: String,
    val isInternet: Boolean
) {
    companion object {
        val MAX_PLAYERS = Player.funNames.size
        const val CONNECT_TIMEOUT_MS = 5_000
        const val SEARCH_TIMEOUT_MS = 15_000L
        private const val INTERNET_TIMEOUT_MESSAGE =
            "No se ha podido entrar en la partida. Comprueba el código y la conexión a internet."
        private const val HOST_LOST_MESSAGE =
            "Se ha perdido la conexión con el anfitrión: ha cerrado la partida o ha salido de la app."

        /** Sesión activa, compartida entre la sala y la pantalla de juego. */
        var current: OnlineSession? = null
            private set

        /** Código aleatorio de 6 cifras para la partida (también para las partidas por internet). */
        fun randomCode(): String = String.format(Locale.ROOT, "%06d", Random.nextInt(1_000_000))

        fun host(context: Context, isInternet: Boolean): OnlineSession {
            current?.disconnect()
            return OnlineSession(context, isHost = true, code = randomCode(), isInternet = isInternet).also {
                current = it
                it.startHosting()
            }
        }

        fun join(context: Context, code: String, isInternet: Boolean): OnlineSession {
            current?.disconnect()
            return OnlineSession(context, isHost = false, code = code, isInternet = isInternet).also {
                current = it
                it.startJoining()
            }
        }
    }

    /** Estado de la sala de espera. */
    data class Lobby(
        // Nombre del jugador de este dispositivo (el invitado lo recibe en "welcome")
        val localPlayerName: String? = null,
        // Jugadores en la sala, el anfitrión primero
        val players: List<String> = emptyList()
    )

    var code: String = code
        private set

    val serviceName: String
        get() = TrivialNsd.SERVICE_PREFIX + code

    private val _lobby = MutableStateFlow(Lobby())
    val lobby: StateFlow<Lobby> = _lobby.asStateFlow()

    // Último estado de la partida: lo que emite el anfitrión o lo que recibe el invitado
    private val _snapshot = MutableStateFlow<GameSnapshot?>(null)
    val snapshot: StateFlow<GameSnapshot?> = _snapshot.asStateFlow()

    // Motivo por el que la sesión ha terminado (rechazo, anfitrión cerrado, sin red...)
    private val _closedReason = MutableStateFlow<String?>(null)
    val closedReason: StateFlow<String?> = _closedReason.asStateFlow()

    // Cuando empieza la partida ya no se admiten jugadores nuevos
    var isGameStarted = false

    // Anfitrión: lógica de la partida (null hasta que se pulsa "Empezar partida")
    var hostGame: HostGame? = null
        private set

    val localPlayerName: String?
        get() = _lobby.value.localPlayerName

    val players: List<String>
        get() = _lobby.value.players

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nsd = TrivialNsd(context)
    private var isClosed = false

    // Anfitrión
    private var serverSocket: ServerSocket? = null
    private val clients = mutableListOf<PeerConnection>()
    private val clientNames = mutableMapOf<PeerConnection, String>()
    private var freeNames = mutableListOf<String>()

    // Invitado
    private var connection: PeerConnection? = null

    // Partida por internet (null en la Wi‑Fi)
    private val room: FirebaseRoom? = if (isInternet) FirebaseRoom { reason -> lost(reason) } else null
    private val memberNames = mutableMapOf<String, String>()   // anfitrión: uid → nombre

    // MARK: - Anfitrión

    private fun startHosting() {
        freeNames = Player.funNames.shuffled().toMutableList()
        val hostName = freeNames.removeAt(0)
        if (room != null) {
            hostOnInternet(room, hostName)
            return
        }
        _lobby.value = Lobby(localPlayerName = hostName, players = listOf(hostName))

        val server = try {
            ServerSocket(0)
        } catch (e: IOException) {
            lost("No se ha podido crear la partida: ${e.localizedMessage}")
            return
        }
        serverSocket = server
        announce(server.localPort)

        scope.launch(Dispatchers.IO) {
            while (isActive) {
                val socket = try {
                    server.accept()
                } catch (e: IOException) {
                    break
                }
                withContext(Dispatchers.Main.immediate) { accept(socket) }
            }
        }
    }

    /** Anuncia la partida; si el nombre ya existía en la red, prueba con otro código. */
    private fun announce(port: Int) {
        nsd.register(serviceName, port, onRegistered = { registeredName ->
            if (isClosed) return@register
            if (registeredName != serviceName) {
                nsd.unregister()
                code = randomCode()
                announce(port)
            }
        }, onFailed = { errorCode ->
            // Con la partida empezada el anuncio ya no hace falta: su fallo no la corta
            if (!isGameStarted) lost("No se ha podido anunciar la partida en la red (error $errorCode).")
        })
    }

    private fun accept(socket: Socket) {
        if (isClosed) {
            runCatching { socket.close() }
            return
        }
        val peer = PeerConnection(socket, scope)
        clients.add(peer)
        peer.start(
            onMessage = { message -> handleFromClient(message, peer) },
            onClosed = { removeClient(peer) }
        )
    }

    private fun handleFromClient(message: NetworkMessage, peer: PeerConnection) {
        if (isClosed || peer !in clients) return
        if (message.type == NetworkMessage.HELLO) {
            // Un "hello" repetido de alguien que ya está dentro se ignora
            if (clientNames.containsKey(peer)) return
            val reason = rejectionReason()
            if (reason != null) {
                peer.send(NetworkMessage.rejected(reason))
                peer.close()
                clients.remove(peer)
                return
            }
            val name = addPlayer()
            clientNames[peer] = name
            peer.send(NetworkMessage.welcome(name))
            broadcast(NetworkMessage.lobby(players))
        } else {
            val name = clientNames[peer] ?: return
            hostGame?.handle(name, message)
        }
    }

    private fun removeClient(peer: PeerConnection) {
        if (!clients.remove(peer)) return
        val name = clientNames.remove(peer) ?: return
        removePlayer(name)
    }

    /** Solo se puede entrar en la sala de espera y si queda sitio. Devuelve null si puede entrar. */
    private fun rejectionReason(): String? = when {
        isGameStarted -> "La partida ya ha empezado."
        players.size >= MAX_PLAYERS || freeNames.isEmpty() -> "La partida está llena."
        else -> null
    }

    /** Da un nombre libre al jugador nuevo y lo añade a la sala. */
    private fun addPlayer(): String {
        val name = freeNames.removeAt(0)
        _lobby.value = _lobby.value.copy(players = players + name)
        return name
    }

    private fun removePlayer(name: String) {
        if (isGameStarted) {
            hostGame?.playerDisconnected(name)
        } else {
            // En la sala de espera se libera su sitio y su nombre
            freeNames.add(name)
            _lobby.value = _lobby.value.copy(players = players - name)
            broadcast(NetworkMessage.lobby(players))
        }
    }

    private fun hostOnInternet(room: FirebaseRoom, hostName: String) {
        failIfNotInLobby("No se ha podido crear la partida. Comprueba la conexión a internet.")
        room.create(
            firstLobby = NetworkMessage.lobby(listOf(hostName)),
            onCreated = {
                // El código lo elige la sala al crearse
                code = room.code
                _lobby.value = Lobby(localPlayerName = hostName, players = listOf(hostName))
            },
            onMemberJoined = { uid ->
                if (memberNames.containsKey(uid)) return@create
                val reason = rejectionReason()
                if (reason != null) {
                    room.rejectMember(uid, reason)
                    return@create
                }
                val name = addPlayer()
                memberNames[uid] = name
                room.acceptMember(uid, name)
                broadcast(NetworkMessage.lobby(players))
            },
            onMemberLeft = { uid ->
                memberNames.remove(uid)?.let { removePlayer(it) }
            },
            onMessage = { uid, message ->
                val name = memberNames[uid] ?: return@create
                hostGame?.handle(name, message)
            }
        )
    }

    /** Envía un mensaje a todos los invitados. */
    fun broadcast(message: NetworkMessage) {
        room?.let {
            it.broadcast(message)
            return
        }
        for (peer in clients) {
            if (clientNames.containsKey(peer)) peer.send(message)
        }
    }

    /** Anfitrión: empieza la partida con los jugadores de la sala y los límites de tiempo elegidos. */
    fun startGame(timeLimit: Int?, questionTimeLimit: Int?) {
        if (!isHost || isGameStarted) return
        isGameStarted = true
        // Ya no puede entrar nadie más: se deja de anunciar la partida y de aceptar conexiones
        nsd.unregister()
        runCatching { serverSocket?.close() }
        serverSocket = null
        val game = HostGame(players, timeLimit, questionTimeLimit) { snapshot -> publish(snapshot) }
        hostGame = game
        game.start()
        game.startTimer(scope)
    }

    /** Anfitrión: acción del jugador local; pasa por la misma lógica que las de los invitados. */
    fun act(message: NetworkMessage) {
        val game = hostGame
        if (game != null) {
            game.handle(localPlayerName ?: return, message)
        } else {
            send(message)
        }
    }

    /** Anfitrión: publica el estado de la partida para la pantalla local y para los invitados. */
    private fun publish(snapshot: GameSnapshot) {
        _snapshot.value = snapshot
        broadcast(NetworkMessage.snapshot(snapshot))
    }

    // MARK: - Invitado

    private fun startJoining() {
        if (room != null) {
            room.join(code, onName = { name ->
                _lobby.value = _lobby.value.copy(localPlayerName = name)
            }, onBroadcast = { message -> handleFromHost(message) })
            failIfNotInLobby(INTERNET_TIMEOUT_MESSAGE)
            return
        }
        nsd.discover(serviceName, onResolved = { address, port -> connect(address, port) }, onFailed = { reason ->
            lost(reason)
        })
        failIfNotInLobby("No se encuentra la partida. Comprueba el código y que estáis en la misma red Wi‑Fi.")
    }

    /** Si en 15 segundos no se ha entrado en la sala (sin red, código equivocado...), avisamos. */
    private fun failIfNotInLobby(reason: String) {
        scope.launch {
            delay(SEARCH_TIMEOUT_MS)
            if (!isClosed && localPlayerName == null) lost(reason)
        }
    }

    private fun connect(address: InetAddress, port: Int) {
        if (isClosed || connection != null) return
        scope.launch {
            val socket = withContext(Dispatchers.IO) {
                runCatching {
                    Socket().apply { connect(InetSocketAddress(address, port), CONNECT_TIMEOUT_MS) }
                }.getOrNull()
            }
            if (isClosed) {
                socket?.let { runCatching { it.close() } }
                return@launch
            }
            if (socket == null) {
                lost("No se ha podido conectar con la partida.")
                return@launch
            }
            val peer = PeerConnection(socket, scope)
            connection = peer
            peer.start(
                onMessage = { message -> handleFromHost(message) },
                onClosed = { lost(HOST_LOST_MESSAGE) }
            )
            peer.send(NetworkMessage.hello())
        }
    }

    private fun handleFromHost(message: NetworkMessage) {
        if (isClosed) return
        when (message.type) {
            NetworkMessage.WELCOME -> _lobby.value = _lobby.value.copy(localPlayerName = message.playerName)
            NetworkMessage.LOBBY -> _lobby.value = _lobby.value.copy(players = message.players.orEmpty())
            NetworkMessage.REJECTED -> lost(message.reason ?: "No se ha podido entrar en la partida.")
            NetworkMessage.SNAPSHOT -> message.snapshot?.let { snapshot ->
                isGameStarted = true
                _snapshot.value = snapshot
            }
            else -> {} // Los tipos desconocidos se ignoran
        }
    }

    /** Invitado: envía un mensaje al anfitrión. */
    fun send(message: NetworkMessage) {
        room?.send(message)
        connection?.send(message)
    }

    // MARK: - Común

    private fun lost(reason: String) {
        if (isClosed) return
        disconnect()
        _closedReason.value = reason
    }

    /** Cierra todas las conexiones y deja de anunciar o buscar la partida. */
    fun disconnect() {
        if (isClosed) return
        isClosed = true
        hostGame?.stopTimer()
        room?.close()
        nsd.release()
        connection?.close()
        connection = null
        for (peer in clients) peer.close()
        clients.clear()
        clientNames.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null
        scope.cancel()
        if (current === this) current = null
    }
}
