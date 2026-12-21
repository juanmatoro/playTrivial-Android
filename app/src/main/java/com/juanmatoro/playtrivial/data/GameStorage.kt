package com.juanmatoro.playtrivial.data

import android.content.Context
import com.google.gson.Gson
import androidx.core.content.edit

/** Estado de una partida pausada. */
data class SavedGame(
    val players: List<Player>,
    val currentPlayerIndex: Int,
    // Límite de tiempo de la partida y tiempo restante, en segundos (null = sin límite)
    val timeLimit: Int? = null,
    val remainingSeconds: Int? = null,
    // Límite de tiempo para responder cada pregunta, en segundos (null = sin límite)
    val questionTimeLimit: Int? = null,
    // Preguntas que ya le han salido a cada jugador (por nombre), para no repetirlas
    val askedQuestions: Map<String, List<String>>? = null
) {
    val currentPlayer: Player
        get() = players[currentPlayerIndex]
}

/**
 * Guarda la partida pausada en SharedPreferences como JSON
 * (el equivalente a UserDefaults en iOS).
 */
object GameStorage {

    private const val PREFS_NAME = "playTrivial"
    private const val KEY = "savedGame"

    private val gson = Gson()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(context: Context, game: SavedGame) {
        prefs(context).edit {
            putString(KEY, gson.toJson(game))
        }
    }

    fun load(context: Context): SavedGame? {
        val json = prefs(context).getString(KEY, null) ?: return null
        return runCatching { gson.fromJson(json, SavedGame::class.java) }.getOrNull()
    }

    fun delete(context: Context) {
        prefs(context).edit {
            remove(KEY)
        }
    }

    // Los jugadores viajan entre pantallas como JSON dentro del Intent
    fun encodePlayers(players: List<Player>): String = gson.toJson(players)

    fun decodePlayers(json: String): List<Player> =
        gson.fromJson(json, Array<Player>::class.java).toList()

    // El historial de preguntas también viaja entre pantallas como JSON
    fun encodeAskedQuestions(asked: Map<String, List<String>>): String = gson.toJson(asked)

    @Suppress("UNCHECKED_CAST")
    fun decodeAskedQuestions(json: String?): Map<String, List<String>> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching { gson.fromJson(json, Map::class.java) as Map<String, List<String>> }.getOrDefault(emptyMap())
    }
}
