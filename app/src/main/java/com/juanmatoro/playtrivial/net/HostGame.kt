package com.juanmatoro.playtrivial.net

import com.juanmatoro.playtrivial.data.AskedQuestions
import com.juanmatoro.playtrivial.data.Player
import com.juanmatoro.playtrivial.data.Question
import com.juanmatoro.playtrivial.data.TrivialRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lógica de la partida en red. Solo la ejecuta el anfitrión: dado, pregunta, turnos,
 * temporizadores, puntuación y fin de partida. Después de cada cambio publica un
 * snapshot con `onChanged`, que el anfitrión pinta en su pantalla y envía a los invitados.
 *
 * Las acciones del propio anfitrión pasan por `handle()` igual que las de los invitados.
 * No depende de Android: se puede probar en la JVM.
 */
class HostGame(
    playerNames: List<String>,
    private val timeLimit: Int?,
    private val questionTimeLimit: Int?,
    private val onChanged: (GameSnapshot) -> Unit
) {
    val players: List<Player> = playerNames.map { Player(name = it) }
    var currentPlayerIndex = 0
        private set
    var currentQuestion: Question? = null
        private set
    var selectedAnswer: Int? = null
        private set
    var remainingSeconds: Int? = timeLimit
        private set
    var questionRemainingSeconds: Int? = null
        private set
    var isTimeUp = false
        private set
    var isFinished = false
        private set
    var resultMessage: String? = null
        private set
    val disconnectedPlayers = mutableSetOf<String>()

    private var lastAnswerWasCorrect = false
    private var timerJob: Job? = null
    // Preguntas que ya le han salido a cada jugador, para no repetírselas
    private val askedQuestions = AskedQuestions()

    val currentPlayer: Player
        get() = players[currentPlayerIndex]

    val isQuestionPending: Boolean
        get() = currentQuestion != null && selectedAnswer == null

    /** Publica el primer estado: para los invitados significa que la partida ha empezado. */
    fun start() {
        publish()
    }

    /** Acción de un jugador. Se ignoran las que no son del jugador en turno o no encajan con la fase. */
    fun handle(playerName: String, message: NetworkMessage) {
        if (isFinished || playerName != currentPlayer.name) return
        when (message.type) {
            NetworkMessage.ROLL_DICE -> if (currentQuestion == null && !isTimeUp) rollDice()
            NetworkMessage.ANSWER -> {
                val index = message.index ?: return
                val question = currentQuestion ?: return
                if (isQuestionPending && index in question.answers.indices) checkAnswer(index)
            }
            NetworkMessage.CONTINUE_TURN -> continueTurn()
            else -> {} // Los tipos desconocidos se ignoran
        }
    }

    // MARK: - Turnos

    private fun startTurn() {
        currentQuestion = null
        selectedAnswer = null
        questionRemainingSeconds = null
        resultMessage = null
        publish()
    }

    /** Pasa el turno al siguiente jugador que no esté desconectado. */
    private fun nextTurn() {
        for (step in 1..players.size) {
            val candidate = (currentPlayerIndex + step) % players.size
            if (players[candidate].name !in disconnectedPlayers) {
                currentPlayerIndex = candidate
                break
            }
        }
        startTurn()
    }

    private fun rollDice() {
        val category = TrivialRepository.randomCategory()
        currentQuestion = askedQuestions.next(currentPlayer.name, category)
        selectedAnswer = null
        resultMessage = null
        // Empieza la cuenta atrás para responder
        questionRemainingSeconds = questionTimeLimit
        publish()
    }

    /** Comprueba la respuesta. `null` significa que se acabó el tiempo de la pregunta (cuenta como fallo). */
    private fun checkAnswer(index: Int?) {
        val question = currentQuestion ?: return
        if (selectedAnswer != null) return

        // -1 marca la pregunta como respondida sin resaltar ninguna respuesta en rojo
        selectedAnswer = index ?: -1
        val isCorrect = index != null && question.isCorrect(index)
        lastAnswerWasCorrect = isCorrect
        currentPlayer.stats.register(question.category, isCorrect)

        val text = StringBuilder()
        if (isCorrect) {
            text.append("¡Correcto! 🎉 ")
            if (currentPlayer.wonCategories.contains(question.category)) {
                text.append("Ya tenías el quesito de ${question.category.displayName}.")
            } else {
                currentPlayer.wonCategories.add(question.category)
                text.append("Has conseguido el quesito de ${question.category.displayName}.")
            }
        } else {
            text.append(if (index == null) "⏳ ¡Tiempo agotado! " else "Incorrecto 😢 ")
            text.append("La respuesta correcta era: ${question.answers[question.correctAnswer]}.")
        }
        if (isTimeUp) {
            text.append(" ⏰ Se acabó el tiempo.")
        }
        resultMessage = text.toString()
        publish()
    }

    /** Tras ver el resultado: el jugador sigue (acierto) o pasa el turno (fallo o tiempo agotado). */
    private fun continueTurn() {
        if (selectedAnswer == null) return
        if (currentPlayer.hasWon || isTimeUp) {
            finish()
        } else if (lastAnswerWasCorrect) {
            startTurn()
        } else {
            nextTurn()
        }
    }

    private fun finish() {
        if (isFinished) return
        isFinished = true
        stopTimer()
        publish()
    }

    // MARK: - Tiempo

    /** Arranca el reloj (una vez por segundo) si la partida tiene algún límite de tiempo. */
    fun startTimer(scope: CoroutineScope) {
        if ((timeLimit == null && questionTimeLimit == null) || timerJob != null || isFinished) return
        timerJob = scope.launch {
            while (isActive && !isFinished) {
                delay(1_000)
                if (!isActive) break
                tick()
            }
        }
    }

    fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    /** Un segundo menos en los relojes activos. Publica siempre para que los invitados vean la cuenta atrás. */
    fun tick() {
        if (isFinished) return
        questionTick()
        gameTick()
        publish()
    }

    private fun questionTick() {
        val seconds = questionRemainingSeconds ?: return
        if (!isQuestionPending) return
        questionRemainingSeconds = (seconds - 1).coerceAtLeast(0)
        if (questionRemainingSeconds == 0) {
            checkAnswer(null)
        }
    }

    private fun gameTick() {
        val seconds = remainingSeconds ?: return
        if (isTimeUp) return
        remainingSeconds = (seconds - 1).coerceAtLeast(0)
        if (remainingSeconds == 0) {
            isTimeUp = true
            // Si hay una pregunta en pantalla se termina cuando el jugador pulse "Continuar"
            if (currentQuestion == null) finish()
        }
    }

    // MARK: - Desconexiones

    /** Un invitado se ha ido: se saltan sus turnos y, si era el suyo, pasa al siguiente. */
    fun playerDisconnected(name: String) {
        if (name !in players.map { it.name }) return
        disconnectedPlayers.add(name)
        if (isFinished) {
            return
        }
        if (currentPlayer.name == name) {
            nextTurn()
        } else {
            publish()
        }
    }

    // MARK: - Snapshot

    fun snapshot(): GameSnapshot {
        return GameSnapshot(
            players = players.map { PlayerState.from(it, disconnected = it.name in disconnectedPlayers) },
            currentPlayerIndex = currentPlayerIndex,
            question = currentQuestion,
            selectedAnswer = selectedAnswer,
            remainingSeconds = remainingSeconds,
            questionRemainingSeconds = if (isQuestionPending) questionRemainingSeconds else null,
            isTimeUp = isTimeUp,
            resultMessage = resultMessage,
            isFinished = isFinished
        )
    }

    private fun publish() {
        onChanged(snapshot())
    }
}
