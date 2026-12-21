package com.juanmatoro.playtrivial.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.ImageView
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.juanmatoro.playtrivial.R
import com.juanmatoro.playtrivial.data.Category
import com.juanmatoro.playtrivial.data.GameStorage
import com.juanmatoro.playtrivial.data.Player
import com.juanmatoro.playtrivial.data.Question
import com.juanmatoro.playtrivial.data.SavedGame
import com.juanmatoro.playtrivial.data.TrivialRepository
import com.juanmatoro.playtrivial.databinding.ActivityGameBinding
import com.juanmatoro.playtrivial.utils.setCapsule
import com.juanmatoro.playtrivial.utils.setCircle

/** Pantalla de juego: tirar el dado, responder y repartir los turnos. */
class GameActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PLAYERS = "players"
        const val EXTRA_CURRENT_PLAYER_INDEX = "currentPlayerIndex"
        const val EXTRA_TIME_LIMIT = "timeLimit"
        const val EXTRA_REMAINING_SECONDS = "remainingSeconds"
        const val EXTRA_QUESTION_TIME_LIMIT = "questionTimeLimit"
    }

    private lateinit var binding: ActivityGameBinding
    private lateinit var answerAdapter: AnswerAdapter

    private var players: List<Player> = Player.randomPlayers(count = 1)
    private var currentPlayerIndex = 0
    private var currentQuestion: Question? = null
    private var selectedAnswer: Int? = null

    // Límite de tiempo de la partida en segundos (null = sin límite)
    private var timeLimit: Int? = null
    private var remainingSeconds: Int? = null
    private var isTimeUp = false
    private var timerJob: Job? = null

    // Límite de tiempo para responder cada pregunta en segundos (null = sin límite)
    private var questionTimeLimit: Int? = null
    private var questionRemainingSeconds: Int? = null

    private val isQuestionPending: Boolean
        get() = currentQuestion != null && selectedAnswer == null

    // Alerta abierta en este momento (equivale a presentedViewController en iOS)
    private var currentDialog: AlertDialog? = null

    private val isDialogShowing: Boolean
        get() = currentDialog?.isShowing == true

    private val currentPlayer: Player
        get() = players[currentPlayerIndex]

    // Al volver de la pantalla de victoria con «Jugar de nuevo» se reinicia la partida
    private val victoryLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        resetGame()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGameBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.appBar.updatePadding(top = bars.top, left = bars.left, right = bars.right)
            binding.content.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
            insets
        }

        answerAdapter = AnswerAdapter { index -> checkAnswer(index) }
        binding.answersList.adapter = answerAdapter
        binding.rollDiceButton.setOnClickListener { rollDiceClicked() }

        // El botón/gesto «atrás» del sistema no abandona la partida por accidente:
        // muestra las mismas opciones que «Salir»
        onBackPressedDispatcher.addCallback(this) { exitClicked() }

        // Los jugadores llegan desde la pantalla de selección (partida nueva o guardada)
        intent.getStringExtra(EXTRA_PLAYERS)?.let { json ->
            players = GameStorage.decodePlayers(json)
        }
        currentPlayerIndex = intent.getIntExtra(EXTRA_CURRENT_PLAYER_INDEX, 0)
        timeLimit = intent.getIntExtra(EXTRA_TIME_LIMIT, -1).takeIf { it >= 0 }
        remainingSeconds = intent.getIntExtra(EXTRA_REMAINING_SECONDS, -1).takeIf { it >= 0 }
        questionTimeLimit = intent.getIntExtra(EXTRA_QUESTION_TIME_LIMIT, -1).takeIf { it >= 0 }

        startTurn()
        updateTimerLabel()
    }

    override fun onStart() {
        super.onStart()
        startTimer()
    }

    override fun onStop() {
        super.onStop()
        // Los relojes se paran al salir de la pantalla (guardar, salir o pantalla final)
        stopTimer()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_game, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_exit) {
            exitClicked()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun resetGame() {
        // Mismos jugadores, pero sin quesitos ni estadísticas
        players = players.map { player ->
            Player(name = player.name)
        }
        currentPlayerIndex = 0
        remainingSeconds = timeLimit
        isTimeUp = false
        startTurn()
        updateTimerLabel()
        startTimer()
    }

    /** Prepara la pantalla para que el jugador actual tire el dado. */
    private fun startTurn() {
        currentQuestion = null
        selectedAnswer = null
        questionRemainingSeconds = null
        updateQuestionTimerLabel()

        if (players.size > 1) {
            supportActionBar?.title = getString(R.string.turn_of, currentPlayer.name)
            binding.questionLabel.text = getString(R.string.roll_dice_hint_player, currentPlayer.name)
        } else {
            supportActionBar?.title = getString(R.string.game_title)
            binding.questionLabel.text = getString(R.string.roll_dice_hint)
        }
        showCategory(null)
        binding.rollDiceButton.isEnabled = true

        answerAdapter.show(currentQuestion, selectedAnswer)
        updateCheeses()
    }

    /** Pasa el turno al siguiente jugador (vuelve al primero después del último). */
    private fun nextTurn() {
        currentPlayerIndex = (currentPlayerIndex + 1) % players.size
        startTurn()
    }

    /**
     * Muestra la categoría actual como una etiqueta informativa (no pulsable).
     * Sin categoría se ve como una etiqueta gris; con categoría se rellena con su color.
     */
    private fun showCategory(category: Category?) {
        if (category != null) {
            binding.categoryView.setCapsule(ContextCompat.getColor(this, category.colorRes))
            binding.categoryImageView.setImageResource(category.iconRes)
            binding.categoryImageView.setColorFilter(Color.WHITE)
            binding.categoryLabel.text = category.displayName
            binding.categoryLabel.setTextColor(Color.WHITE)
        } else {
            val fill = MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorSurfaceVariant)
            val onFill = MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorOnSurfaceVariant)
            binding.categoryView.setCapsule(fill)
            binding.categoryImageView.setImageResource(R.drawable.ic_question_mark)
            binding.categoryImageView.setColorFilter(onFill)
            binding.categoryLabel.text = getString(R.string.no_category)
            binding.categoryLabel.setTextColor(onFill)
        }
    }

    /** Muestra los quesitos del jugador que tiene el turno. */
    private fun updateCheeses() {
        for (i in 0 until binding.cheesesRow.childCount) {
            val cheeseView = binding.cheesesRow.getChildAt(i)
            // El tag de cada vista coincide con el ordinal de su categoría
            val category = Category.entries[cheeseView.tag.toString().toInt()]
            val color = ContextCompat.getColor(this, category.colorRes)
            if (currentPlayer.wonCategories.contains(category)) {
                cheeseView.setCircle(fillColor = color, strokeColor = color, strokeWidthDp = 0f)
            } else {
                cheeseView.setCircle(fillColor = null, strokeColor = color, strokeWidthDp = 2f)
            }
            cheeseView.contentDescription = category.displayName
        }
    }

    // MARK: - Acciones

    private fun rollDiceClicked() {
        val category = TrivialRepository.randomCategory()
        val question = TrivialRepository.randomQuestion(category)
        currentQuestion = question
        selectedAnswer = null

        showCategory(category)
        binding.questionLabel.text = question.text

        // Empieza la cuenta atrás para responder
        questionRemainingSeconds = questionTimeLimit
        updateQuestionTimerLabel()

        // No se puede volver a tirar hasta responder la pregunta
        binding.rollDiceButton.isEnabled = false
        answerAdapter.show(question, selectedAnswer)
    }

    // MARK: - Tiempo de la partida y de la pregunta

    private fun startTimer() {
        if ((timeLimit == null && questionTimeLimit == null) || timerJob != null) return
        // Corrutina ligada al ciclo de vida que descuenta un segundo cada vez (sirve para los dos relojes)
        timerJob = lifecycleScope.launch {
            while (isActive) {
                delay(1_000)
                if (!isActive) return@launch
                timerTick()
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun timerTick() {
        questionTimerTick()

        val seconds = remainingSeconds ?: return
        if (isTimeUp) return
        remainingSeconds = (seconds - 1).coerceAtLeast(0)
        updateTimerLabel()

        if (remainingSeconds == 0) {
            isTimeUp = true
            binding.rollDiceButton.isEnabled = false
            // Si hay una pregunta pendiente o una alerta abierta, se termina al cerrarla
            finishIfTimeIsUp()
        }
    }

    private fun questionTimerTick() {
        val seconds = questionRemainingSeconds ?: return
        if (!isQuestionPending) return
        questionRemainingSeconds = (seconds - 1).coerceAtLeast(0)
        updateQuestionTimerLabel()

        // Si se agota, cuenta como fallo (esperando a que se cierre cualquier alerta abierta)
        if (questionRemainingSeconds == 0 && !isDialogShowing) {
            checkAnswer(null)
        }
    }

    private fun updateQuestionTimerLabel() {
        val seconds = questionRemainingSeconds
        if (seconds == null || !isQuestionPending) {
            binding.questionTimerLabel.isVisible = false
            return
        }
        binding.questionTimerLabel.isVisible = true
        binding.questionTimerLabel.text = getString(R.string.question_timer, seconds)
        // En los últimos 10 segundos se pone en rojo
        binding.questionTimerLabel.setTextColor(
            if (seconds <= 10) {
                ContextCompat.getColor(this, R.color.answer_wrong)
            } else {
                MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorOnSurfaceVariant)
            }
        )
    }

    private fun updateTimerLabel() {
        val seconds = remainingSeconds
        if (seconds == null) {
            binding.timerLabel.isVisible = false
            return
        }
        binding.timerLabel.isVisible = true
        binding.timerLabel.text = getString(R.string.game_timer, seconds / 60, seconds % 60)
        // En el último minuto el reloj se pone en rojo
        binding.timerLabel.setTextColor(
            if (seconds <= 60) {
                ContextCompat.getColor(this, R.color.answer_wrong)
            } else {
                MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorOnSurface)
            }
        )
    }

    /**
     * Termina la partida por tiempo si se ha agotado y no hay una pregunta ni una alerta pendiente.
     * Devuelve true si la partida ha terminado.
     */
    private fun finishIfTimeIsUp(): Boolean {
        if (!isTimeUp || isQuestionPending || isDialogShowing) return false
        GameStorage.delete(this)
        goToVictory()
        return true
    }

    /** Pregunta si guardar la partida antes de volver a la pantalla de selección de jugadores. */
    private fun exitClicked() {
        if (isDialogShowing) return
        // Solo se puede guardar entre preguntas, para no esquivar una pregunta pendiente
        // (y no si ya se ha acabado el tiempo)
        val canSave = !isQuestionPending && !isTimeUp

        val builder = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.exit_title)
            .setMessage(if (canSave) R.string.exit_message_can_save else R.string.exit_message_cannot_save)
            .setNeutralButton(R.string.keep_playing_button, null)
            .setNegativeButton(R.string.exit_without_saving) { _, _ ->
                GameStorage.delete(this)
                finish()
            }
            // Al seguir jugando (botón o gesto atrás), si el tiempo se acabó mientras tanto se termina
            .setOnDismissListener {
                currentDialog = null
                if (!isFinishing) finishIfTimeIsUp()
            }
        if (canSave) {
            builder.setPositiveButton(R.string.save_and_exit) { _, _ ->
                GameStorage.save(this, SavedGame(players, currentPlayerIndex, timeLimit, remainingSeconds, questionTimeLimit))
                finish()
            }
        }
        val dialog = builder.show()
        currentDialog = dialog
        // «Salir sin guardar» en rojo, como la acción destructiva de iOS
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
            ?.setTextColor(ContextCompat.getColor(this, R.color.answer_wrong))
    }

    /** Comprueba la respuesta elegida. `null` significa que se acabó el tiempo de la pregunta (cuenta como fallo). */
    private fun checkAnswer(index: Int?) {
        val question = currentQuestion ?: return
        if (selectedAnswer != null) return

        // -1 marca la pregunta como respondida sin resaltar ninguna respuesta en rojo
        selectedAnswer = index ?: -1
        answerAdapter.show(question, selectedAnswer)
        updateQuestionTimerLabel()

        val isCorrect = index != null && question.isCorrect(index)
        currentPlayer.stats.register(question.category, isCorrect)

        val title: String
        var message: String
        if (isCorrect) {
            title = getString(R.string.correct_title)
            if (currentPlayer.wonCategories.contains(question.category)) {
                message = getString(R.string.cheese_already_won, question.category.displayName)
            } else {
                currentPlayer.wonCategories.add(question.category)
                updateCheeses()
                message = getString(R.string.cheese_won, question.category.displayName)
            }
            if (isTimeUp && !currentPlayer.hasWon) {
                message += "\n\n" + getString(R.string.time_over_message)
            } else if (players.size > 1 && !currentPlayer.hasWon) {
                message += "\n\n" + getString(R.string.keep_playing, currentPlayer.name)
            }
        } else {
            title = getString(if (index == null) R.string.question_time_up_title else R.string.wrong_title)
            message = getString(R.string.correct_answer_was, question.answers[question.correctAnswer])
            if (isTimeUp) {
                message += "\n\n" + getString(R.string.time_over_message)
            } else if (players.size > 1) {
                val nextPlayer = players[(currentPlayerIndex + 1) % players.size]
                message += "\n\n" + getString(R.string.next_turn, nextPlayer.name)
            }
        }

        // Si acierta sigue tirando; si falla, el turno pasa al siguiente jugador
        currentDialog = MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton(R.string.continue_button) { _, _ ->
                currentDialog = null
                if (currentPlayer.hasWon) {
                    GameStorage.delete(this)
                    goToVictory()
                } else if (finishIfTimeIsUp()) {
                    return@setPositiveButton
                } else if (isCorrect) {
                    binding.rollDiceButton.isEnabled = true
                } else {
                    nextTurn()
                }
            }
            .show()
    }

    private fun goToVictory() {
        val intent = Intent(this, VictoryActivity::class.java)
            .putExtra(VictoryActivity.EXTRA_PLAYERS, GameStorage.encodePlayers(players))
            .putExtra(VictoryActivity.EXTRA_IS_TIME_UP, isTimeUp && !currentPlayer.hasWon)
        victoryLauncher.launch(intent)
    }
}
