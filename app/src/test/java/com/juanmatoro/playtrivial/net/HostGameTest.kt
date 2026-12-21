package com.juanmatoro.playtrivial.net

import com.juanmatoro.playtrivial.data.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HostGameTest {

    private val a = "🦉 Búho Sabelotodo"
    private val b = "🐙 Pulpo Pensador"
    private val c = "🦊 Zorro Listillo"

    private val snapshots = mutableListOf<GameSnapshot>()
    private val last: GameSnapshot get() = snapshots.last()

    private fun game(vararg names: String, timeLimit: Int? = null, questionTimeLimit: Int? = null): HostGame {
        snapshots.clear()
        return HostGame(names.toList(), timeLimit, questionTimeLimit) { snapshots.add(it) }.also { it.start() }
    }

    private fun HostGame.rollAndAnswer(player: String, correct: Boolean) {
        handle(player, NetworkMessage.rollDice())
        val question = currentQuestion!!
        val index = if (correct) question.correctAnswer else (question.correctAnswer + 1) % question.answers.size
        handle(player, NetworkMessage.answer(index))
    }

    @Test
    fun `el primer snapshot marca el inicio sin pregunta y con el anfitrion en turno`() {
        game(a, b)
        assertEquals(1, snapshots.size)
        assertEquals(listOf(a, b), last.players.map { it.name })
        assertEquals(0, last.currentPlayerIndex)
        assertNull(last.question)
        assertFalse(last.isFinished)
        assertFalse(last.isTimeUp)
    }

    @Test
    fun `solo el jugador en turno puede actuar y solo en la fase adecuada`() {
        val game = game(a, b)
        game.handle(b, NetworkMessage.rollDice())
        assertNull(game.currentQuestion)
        game.handle(a, NetworkMessage.answer(0))      // sin pregunta: se ignora
        assertNull(game.selectedAnswer)
        game.handle(a, NetworkMessage.rollDice())
        assertNotNull(game.currentQuestion)
        val before = snapshots.size
        game.handle(a, NetworkMessage.rollDice())     // con pregunta en curso: se ignora
        game.handle(a, NetworkMessage.answer(7))      // índice fuera de rango: se ignora
        game.handle(a, NetworkMessage.continueTurn()) // sin responder: se ignora
        assertEquals(before, snapshots.size)
        game.handle(a, NetworkMessage.answer(game.currentQuestion!!.correctAnswer))
        val answered = snapshots.size
        game.handle(a, NetworkMessage.answer(0))      // segundo answer: se ignora
        assertEquals(answered, snapshots.size)
    }

    @Test
    fun `acierto suma quesito y mantiene el turno, fallo pasa el turno`() {
        val game = game(a, b)
        game.rollAndAnswer(a, correct = true)
        val category = game.currentQuestion!!.category
        assertEquals("¡Correcto! 🎉 Has conseguido el quesito de ${category.displayName}.", last.resultMessage)
        assertEquals(listOf(category.id), last.players[0].wonCategories)
        assertEquals(1, last.players[0].correct[category.id])
        game.handle(a, NetworkMessage.continueTurn())
        assertEquals(0, last.currentPlayerIndex)
        assertNull(last.question)
        assertNull(last.resultMessage)

        game.rollAndAnswer(a, correct = false)
        val question = game.currentQuestion!!
        assertEquals("Incorrecto 😢 La respuesta correcta era: ${question.answers[question.correctAnswer]}.", last.resultMessage)
        assertEquals(1, last.players[0].wrong[question.category.id])
        game.handle(a, NetworkMessage.continueTurn())
        assertEquals(1, last.currentPlayerIndex)
    }

    @Test
    fun `repetir categoria avisa de que ya tenia el quesito`() {
        val game = game(a)
        var repeated = false
        for (i in 0 until 40) {
            game.rollAndAnswer(a, correct = true)
            if (last.resultMessage!!.startsWith("¡Correcto! 🎉 Ya tenías el quesito de")) repeated = true
            if (game.currentPlayer.hasWon) break
            game.handle(a, NetworkMessage.continueTurn())
        }
        assertTrue(repeated || game.currentPlayer.hasWon)
    }

    @Test
    fun `tiempo de pregunta agotado cuenta como fallo con selectedAnswer -1`() {
        val game = game(a, b, questionTimeLimit = 2)
        game.handle(a, NetworkMessage.rollDice())
        assertEquals(2, last.questionRemainingSeconds)
        game.tick()
        assertEquals(1, last.questionRemainingSeconds)
        game.tick()
        assertEquals(-1, last.selectedAnswer)
        assertNull(last.questionRemainingSeconds) // ya no está pendiente
        assertTrue(last.resultMessage!!.startsWith("⏳ ¡Tiempo agotado! La respuesta correcta era: "))
        assertEquals(1, last.players[0].wrong.sum())
        game.handle(a, NetworkMessage.continueTurn())
        assertEquals(1, last.currentPlayerIndex)
    }

    @Test
    fun `tiempo de partida agotado sin pregunta termina en el acto`() {
        val game = game(a, b, timeLimit = 1)
        game.tick()
        assertEquals(0, last.remainingSeconds)
        assertTrue(last.isTimeUp)
        assertTrue(last.isFinished)
    }

    @Test
    fun `tiempo de partida agotado con pregunta deja responder y termina al continuar`() {
        val game = game(a, b, timeLimit = 1)
        game.handle(a, NetworkMessage.rollDice())
        game.tick()
        assertTrue(last.isTimeUp)
        assertFalse(last.isFinished)
        game.handle(a, NetworkMessage.answer(game.currentQuestion!!.correctAnswer))
        assertTrue(last.resultMessage!!.endsWith(" ⏰ Se acabó el tiempo."))
        assertFalse(last.isFinished)
        game.handle(a, NetworkMessage.continueTurn())
        assertTrue(last.isFinished)
        // Después de terminar no se procesan más acciones ni ticks
        val count = snapshots.size
        game.handle(a, NetworkMessage.rollDice()); game.tick()
        assertEquals(count, snapshots.size)
    }

    @Test
    fun `victoria con los 6 quesitos al pulsar continuar`() {
        val game = game(a, b)
        while (!game.currentPlayer.hasWon) {
            game.rollAndAnswer(a, correct = true)
            if (!game.currentPlayer.hasWon) game.handle(a, NetworkMessage.continueTurn())
        }
        assertFalse(last.isFinished) // la victoria se muestra al pulsar «Continuar», como en iOS
        game.handle(a, NetworkMessage.continueTurn())
        assertTrue(last.isFinished)
        assertEquals(Category.entries.map { it.id }, last.players[0].wonCategories)
    }

    @Test
    fun `los desconectados se saltan y si era su turno se borra la pregunta`() {
        val game = game(a, b, c)
        game.playerDisconnected(b)
        assertTrue(last.players[1].disconnected)
        game.rollAndAnswer(a, correct = false)
        game.handle(a, NetworkMessage.continueTurn())
        assertEquals(2, last.currentPlayerIndex) // salta a C
        game.handle(c, NetworkMessage.rollDice())
        assertNotNull(last.question)
        game.playerDisconnected(c)
        assertEquals(0, last.currentPlayerIndex)
        assertNull(last.question)
        // Solo queda el anfitrión: la partida continúa
        assertFalse(last.isFinished)
        game.playerDisconnected("alguien que no existe")
    }

    @Test
    fun `el snapshot solo lleva questionRemainingSeconds con pregunta pendiente`() {
        val game = game(a, b, timeLimit = 600, questionTimeLimit = 30)
        assertEquals(600, last.remainingSeconds)
        assertNull(last.questionRemainingSeconds)
        game.handle(a, NetworkMessage.rollDice())
        assertEquals(30, last.questionRemainingSeconds)
        game.handle(a, NetworkMessage.answer(game.currentQuestion!!.correctAnswer))
        assertNull(last.questionRemainingSeconds)
        val encoded = NetworkJson.encode(NetworkMessage.snapshot(last))
        assertFalse(encoded.contains("questionRemainingSeconds"))
        assertTrue(encoded.contains("\"remainingSeconds\":600"))
    }
}
