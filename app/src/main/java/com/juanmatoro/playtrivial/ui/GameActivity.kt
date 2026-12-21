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
import androidx.core.view.updatePadding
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
    }

    private lateinit var binding: ActivityGameBinding
    private lateinit var answerAdapter: AnswerAdapter

    private var players: List<Player> = Player.randomPlayers(count = 1)
    private var currentPlayerIndex = 0
    private var currentQuestion: Question? = null
    private var selectedAnswer: Int? = null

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

        startTurn()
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
        startTurn()
    }

    /** Prepara la pantalla para que el jugador actual tire el dado. */
    private fun startTurn() {
        currentQuestion = null
        selectedAnswer = null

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

        // No se puede volver a tirar hasta responder la pregunta
        binding.rollDiceButton.isEnabled = false
        answerAdapter.show(question, selectedAnswer)
    }

    /** Pregunta si guardar la partida antes de volver a la pantalla de selección de jugadores. */
    private fun exitClicked() {
        // Solo se puede guardar entre preguntas, para no esquivar una pregunta pendiente
        val canSave = currentQuestion == null || selectedAnswer != null

        val builder = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.exit_title)
            .setMessage(if (canSave) R.string.exit_message_can_save else R.string.exit_message_cannot_save)
            .setNeutralButton(R.string.keep_playing_button, null)
            .setNegativeButton(R.string.exit_without_saving) { _, _ ->
                GameStorage.delete(this)
                finish()
            }
        if (canSave) {
            builder.setPositiveButton(R.string.save_and_exit) { _, _ ->
                GameStorage.save(this, SavedGame(players, currentPlayerIndex))
                finish()
            }
        }
        val dialog = builder.show()
        // «Salir sin guardar» en rojo, como la acción destructiva de iOS
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
            ?.setTextColor(ContextCompat.getColor(this, R.color.answer_wrong))
    }

    private fun checkAnswer(index: Int) {
        val question = currentQuestion ?: return
        if (selectedAnswer != null) return

        selectedAnswer = index
        answerAdapter.show(question, index)

        val isCorrect = question.isCorrect(index)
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
            if (players.size > 1 && !currentPlayer.hasWon) {
                message += "\n\n" + getString(R.string.keep_playing, currentPlayer.name)
            }
        } else {
            title = getString(R.string.wrong_title)
            message = getString(R.string.correct_answer_was, question.answers[question.correctAnswer])
            if (players.size > 1) {
                val nextPlayer = players[(currentPlayerIndex + 1) % players.size]
                message += "\n\n" + getString(R.string.next_turn, nextPlayer.name)
            }
        }

        // Si acierta sigue tirando; si falla, el turno pasa al siguiente jugador
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton(R.string.continue_button) { _, _ ->
                if (currentPlayer.hasWon) {
                    GameStorage.delete(this)
                    goToVictory()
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
            .putExtra(VictoryActivity.EXTRA_WINNER_INDEX, currentPlayerIndex)
            .putExtra(VictoryActivity.EXTRA_PLAYERS, GameStorage.encodePlayers(players))
        victoryLauncher.launch(intent)
    }
}
