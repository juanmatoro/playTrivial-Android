package com.juanmatoro.playtrivial.net

import com.juanmatoro.playtrivial.data.Category
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkMessageTest {

    // Snapshot de ejemplo de la especificación del protocolo (compartida con iOS)
    private val exampleSnapshot = """
        {
          "type": "snapshot",
          "snapshot": {
            "players": [
              {"name": "🦉 Búho Sabelotodo", "wonCategories": [0, 4], "correct": [2, 0, 0, 1, 1, 0], "wrong": [0, 1, 1, 0, 0, 2], "disconnected": false},
              {"name": "🐙 Pulpo Pensador", "wonCategories": [2, 3, 5], "correct": [0, 0, 1, 2, 0, 1], "wrong": [1, 0, 0, 0, 2, 0], "disconnected": false},
              {"name": "🐧 Pingüino Preguntón", "wonCategories": [], "correct": [0, 0, 0, 0, 0, 0], "wrong": [0, 1, 0, 0, 0, 0], "disconnected": true}
            ],
            "currentPlayerIndex": 1,
            "question": {"category": 2, "text": "¿En qué año llegó Colón a América?", "answers": ["1492", "1512", "1453", "1498"], "correctAnswer": 0},
            "selectedAnswer": 0,
            "remainingSeconds": 754,
            "isTimeUp": false,
            "resultMessage": "¡Correcto! 🎉 Has conseguido el quesito de Historia.",
            "isFinished": false
          }
        }
    """.trimIndent()

    @Test
    fun `decodifica el snapshot de ejemplo y lo vuelve a codificar con las mismas claves`() {
        val message = NetworkJson.decode(exampleSnapshot)
        assertNotNull(message)
        val snapshot = message!!.snapshot!!
        assertEquals(NetworkMessage.SNAPSHOT, message.type)
        assertEquals(3, snapshot.players.size)
        assertEquals("🐧 Pingüino Preguntón", snapshot.players[2].name)
        assertTrue(snapshot.players[2].disconnected)
        assertEquals(Category.HISTORY, snapshot.question?.category)
        assertEquals(0, snapshot.selectedAnswer)
        assertEquals(754, snapshot.remainingSeconds)
        assertNull(snapshot.questionRemainingSeconds)
        assertFalse(snapshot.isTimeUp)
        assertFalse(snapshot.isFinished)

        val encoded = NetworkJson.encode(message)
        val expected = Json.parseToJsonElement(exampleSnapshot).jsonObject
        val actual = Json.parseToJsonElement(encoded).jsonObject
        assertEquals(expected, actual)

        // Las claves del snapshot son exactamente las del ejemplo (sin opcionales ausentes ni nulls)
        val snapshotObject = actual["snapshot"]!!.jsonObject
        assertEquals(
            setOf("players", "currentPlayerIndex", "question", "selectedAnswer", "remainingSeconds", "isTimeUp", "resultMessage", "isFinished"),
            snapshotObject.keys
        )
        assertFalse(encoded.contains("null"))
        // Los emoji salen tal cual en UTF-8, sin escapar
        assertTrue(encoded.contains("🦉 Búho Sabelotodo"))
    }

    @Test
    fun `los booleanos obligatorios se envian aunque sean false`() {
        val snapshot = GameSnapshot(
            players = listOf(PlayerState("🦊 Zorro Listillo", emptyList(), List(6) { 0 }, List(6) { 0 })),
            currentPlayerIndex = 0
        )
        val encoded = NetworkJson.encode(NetworkMessage.snapshot(snapshot))
        assertEquals(
            """{"type":"snapshot","snapshot":{"players":[{"name":"🦊 Zorro Listillo","wonCategories":[],"correct":[0,0,0,0,0,0],"wrong":[0,0,0,0,0,0],"disconnected":false}],"currentPlayerIndex":0,"isTimeUp":false,"isFinished":false}}""",
            encoded
        )
    }

    @Test
    fun `los mensajes simples solo llevan los campos que usan`() {
        assertEquals("""{"type":"hello"}""", NetworkJson.encode(NetworkMessage.hello()))
        assertEquals("""{"type":"welcome","playerName":"🐙 Pulpo Pensador"}""", NetworkJson.encode(NetworkMessage.welcome("🐙 Pulpo Pensador")))
        assertEquals("""{"type":"lobby","players":["🦉 Búho Sabelotodo","🐙 Pulpo Pensador"]}""", NetworkJson.encode(NetworkMessage.lobby(listOf("🦉 Búho Sabelotodo", "🐙 Pulpo Pensador"))))
        assertEquals("""{"type":"rejected","reason":"La partida está llena."}""", NetworkJson.encode(NetworkMessage.rejected("La partida está llena.")))
        assertEquals("""{"type":"answer","index":2}""", NetworkJson.encode(NetworkMessage.answer(2)))
        assertEquals("""{"type":"rollDice"}""", NetworkJson.encode(NetworkMessage.rollDice()))
        assertEquals("""{"type":"continueTurn"}""", NetworkJson.encode(NetworkMessage.continueTurn()))
    }

    @Test
    fun `al recibir es tolerante con booleanos ausentes y claves desconocidas`() {
        val message = NetworkJson.decode("""{"type":"snapshot","extra":1,"snapshot":{"players":[],"currentPlayerIndex":0,"futuro":true}}""")
        assertNotNull(message)
        assertFalse(message!!.snapshot!!.isTimeUp)
        assertFalse(message.snapshot!!.isFinished)
        // Los tipos desconocidos se decodifican (y luego se ignoran) en vez de romper la conexión
        assertEquals("loQueSea", NetworkJson.decode("""{"type":"loQueSea"}""")?.type)
        // Lo que no es un mensaje válido devuelve null
        assertNull(NetworkJson.decode("esto no es JSON"))
    }

    @Test
    fun `convierte un jugador a estado de red y de vuelta`() {
        val state = PlayerState("🐢 Tortuga Erudita", listOf(4, 0), listOf(2, 0, 0, 1, 1, 0), listOf(0, 1, 1, 0, 0, 2))
        val player = state.toPlayer()
        assertEquals(setOf(Category.GEOGRAPHY, Category.SCIENCE), player.wonCategories)
        assertEquals(4, player.stats.totalCorrect)
        assertEquals(4, player.stats.totalWrong)
        assertEquals(2, player.stats.statsFor(Category.SPORTS).wrong)
        val back = PlayerState.from(player, disconnected = false)
        assertEquals(listOf(0, 4), back.wonCategories) // ordenados al enviar
        assertEquals(state.correct, back.correct)
        assertEquals(state.wrong, back.wrong)
    }
}
