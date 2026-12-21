package com.juanmatoro.playtrivial.net

import com.juanmatoro.playtrivial.data.Category
import com.juanmatoro.playtrivial.data.CategoryStats
import com.juanmatoro.playtrivial.data.GameStats
import com.juanmatoro.playtrivial.data.Player
import com.juanmatoro.playtrivial.data.Question
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Mensaje que se envía entre dispositivos en la partida en red.
 * Es un objeto JSON con "type" y solo los campos que use cada tipo
 * (el mismo formato que la versión iOS: no se debe cambiar por separado).
 */
@Serializable
data class NetworkMessage(
    val type: String,
    val playerName: String? = null,
    val players: List<String>? = null,
    val reason: String? = null,
    val snapshot: GameSnapshot? = null,
    val index: Int? = null
) {
    companion object {
        const val HELLO = "hello"                 // cliente → anfitrión al conectar
        const val WELCOME = "welcome"             // anfitrión → cliente: nombre asignado (playerName)
        const val LOBBY = "lobby"                 // anfitrión → todos: jugadores en la sala (players)
        const val REJECTED = "rejected"           // anfitrión → cliente: partida llena o empezada (reason)
        const val SNAPSHOT = "snapshot"           // anfitrión → todos: estado completo de la partida (snapshot)
        const val ROLL_DICE = "rollDice"          // cliente → anfitrión: tirar el dado
        const val ANSWER = "answer"               // cliente → anfitrión: responder (index)
        const val CONTINUE_TURN = "continueTurn"  // cliente → anfitrión: continuar tras ver el resultado

        fun hello() = NetworkMessage(HELLO)
        fun welcome(playerName: String) = NetworkMessage(WELCOME, playerName = playerName)
        fun lobby(players: List<String>) = NetworkMessage(LOBBY, players = players)
        fun rejected(reason: String) = NetworkMessage(REJECTED, reason = reason)
        fun snapshot(snapshot: GameSnapshot) = NetworkMessage(SNAPSHOT, snapshot = snapshot)
        fun rollDice() = NetworkMessage(ROLL_DICE)
        fun answer(index: Int) = NetworkMessage(ANSWER, index = index)
        fun continueTurn() = NetworkMessage(CONTINUE_TURN)
    }
}

/** Estado completo de la partida que el anfitrión envía a todos los jugadores. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class GameSnapshot(
    val players: List<PlayerState>,
    val currentPlayerIndex: Int,
    val question: Question? = null,
    // -1 = tiempo de la pregunta agotado (ninguna respuesta se marca en rojo)
    val selectedAnswer: Int? = null,
    val remainingSeconds: Int? = null,
    val questionRemainingSeconds: Int? = null,
    // Los booleanos se envían siempre, aunque sean false (iOS los exige)
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val isTimeUp: Boolean = false,
    val resultMessage: String? = null,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val isFinished: Boolean = false
) {
    val currentPlayer: PlayerState
        get() = players[currentPlayerIndex]

    val isQuestionPending: Boolean
        get() = question != null && selectedAnswer == null
}

/** Un jugador tal y como viaja en el snapshot. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PlayerState(
    val name: String,
    // Ids de los quesitos conseguidos (se envían ordenados; al recibir no se supone ningún orden)
    val wonCategories: List<Int>,
    // Aciertos y fallos indexados por el id de la categoría (6 valores)
    val correct: List<Int>,
    val wrong: List<Int>,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val disconnected: Boolean = false
) {
    companion object {
        fun from(player: Player, disconnected: Boolean): PlayerState {
            return PlayerState(
                name = player.name,
                wonCategories = player.wonCategories.map { it.id }.sorted(),
                correct = Category.entries.map { player.stats.statsFor(it).correct },
                wrong = Category.entries.map { player.stats.statsFor(it).wrong },
                disconnected = disconnected
            )
        }
    }

    /** Convierte el estado recibido en un `Player` para las pantallas de juego y de victoria. */
    fun toPlayer(): Player {
        val stats = GameStats()
        for (category in Category.entries) {
            val categoryStats = CategoryStats(
                correct = correct.getOrElse(category.id) { 0 },
                wrong = wrong.getOrElse(category.id) { 0 }
            )
            if (categoryStats.total > 0) {
                stats.set(category, categoryStats)
            }
        }
        return Player(
            name = name,
            wonCategories = wonCategories.mapNotNull { Category.fromId(it) }.toMutableSet(),
            stats = stats
        )
    }
}

/** Codificación JSON compartida por todo el protocolo. */
object NetworkJson {
    val json: Json = Json {
        encodeDefaults = false   // los opcionales a null se omiten
        explicitNulls = false    // y nunca se escribe "null"
        ignoreUnknownKeys = true // claves desconocidas (versiones futuras) se ignoran
    }

    fun encode(message: NetworkMessage): String = json.encodeToString(NetworkMessage.serializer(), message)

    /** Devuelve null si el mensaje no se entiende: el que lo recibe lo ignora. */
    fun decode(text: String): NetworkMessage? {
        return runCatching { json.decodeFromString(NetworkMessage.serializer(), text) }.getOrNull()
    }
}
