package com.juanmatoro.playtrivial.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.updatePadding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.juanmatoro.playtrivial.R
import com.juanmatoro.playtrivial.data.GameStorage
import com.juanmatoro.playtrivial.data.Player
import com.juanmatoro.playtrivial.data.SavedGame
import com.juanmatoro.playtrivial.databinding.ActivityPlayersBinding

/** Pantalla inicial: elegir el número de jugadores o continuar la partida guardada. */
class PlayersActivity : AppCompatActivity() {

    companion object {
        const val MIN_PLAYERS = 1
        val MAX_PLAYERS = Player.funNames.size

        // Duraciones posibles de la partida en minutos (null = sin límite)
        val DURATION_OPTIONS: List<Int?> = listOf(null, 10, 15, 20, 30, 45, 60)

        // Tiempos posibles para responder cada pregunta en segundos (null = sin límite)
        val QUESTION_TIME_OPTIONS: List<Int?> = listOf(null, 30, 45, 60, 90)

        private const val STATE_PLAYERS_COUNT = "playersCount"
        private const val STATE_DURATION = "duration"
        private const val STATE_QUESTION_TIME = "questionTime"
    }

    private lateinit var binding: ActivityPlayersBinding

    private var savedGame: SavedGame? = null
    private var playersCount = MIN_PLAYERS
    private var selectedDuration: Int? = null
    private var selectedQuestionTime: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityPlayersBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val basePadding = binding.content.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.appBar.updatePadding(top = bars.top, left = bars.left, right = bars.right)
            binding.content.updatePadding(
                left = basePadding + bars.left,
                right = basePadding + bars.right,
                bottom = basePadding + bars.bottom
            )
            insets
        }

        playersCount = savedInstanceState?.getInt(STATE_PLAYERS_COUNT) ?: MIN_PLAYERS
        selectedDuration = savedInstanceState?.getInt(STATE_DURATION, 0)?.takeIf { it > 0 }
        selectedQuestionTime = savedInstanceState?.getInt(STATE_QUESTION_TIME, 0)?.takeIf { it > 0 }
        updatePlayersCount()
        updateDurationButton()
        updateQuestionTimeButton()

        binding.decreaseButton.setOnClickListener {
            playersCount = (playersCount - 1).coerceAtLeast(MIN_PLAYERS)
            updatePlayersCount()
        }
        binding.increaseButton.setOnClickListener {
            playersCount = (playersCount + 1).coerceAtMost(MAX_PLAYERS)
            updatePlayersCount()
        }
        binding.durationButton.setOnClickListener { showDurationMenu() }
        binding.questionTimeButton.setOnClickListener { showQuestionTimeMenu() }
        binding.startButton.setOnClickListener { startClicked() }
        binding.continueCard.setOnClickListener { continueClicked() }
        binding.onlineButton.setOnClickListener { onlineClicked() }
    }

    override fun onResume() {
        super.onResume()
        // Se comprueba cada vez que volvemos a esta pantalla (al pausar, salir o ganar)
        loadSavedGame()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_PLAYERS_COUNT, playersCount)
        outState.putInt(STATE_DURATION, selectedDuration ?: 0)
        outState.putInt(STATE_QUESTION_TIME, selectedQuestionTime ?: 0)
    }

    /**
     * Menú desplegable con opciones marcables (equivale al UIButton con menú de iOS).
     * @param titles texto de cada opción; `selectedIndex` es la marcada.
     */
    private fun showOptionsMenu(anchor: View, titles: List<String>, selectedIndex: Int, onSelected: (Int) -> Unit) {
        val popup = PopupMenu(this, anchor)
        titles.forEachIndexed { index, title ->
            popup.menu.add(0, index, index, title).apply {
                isCheckable = true
                isChecked = index == selectedIndex
            }
        }
        popup.menu.setGroupCheckable(0, true, true)
        popup.setOnMenuItemClickListener { item ->
            onSelected(item.itemId)
            true
        }
        popup.show()
    }

    /** Menú desplegable para elegir la duración máxima de la partida. */
    private fun showDurationMenu() {
        showOptionsMenu(
            binding.durationButton,
            DURATION_OPTIONS.map { durationTitle(it) },
            DURATION_OPTIONS.indexOf(selectedDuration)
        ) { index ->
            selectedDuration = DURATION_OPTIONS[index]
            updateDurationButton()
        }
    }

    /** Menú desplegable para elegir el tiempo máximo para responder cada pregunta. */
    private fun showQuestionTimeMenu() {
        showOptionsMenu(
            binding.questionTimeButton,
            QUESTION_TIME_OPTIONS.map { questionTimeTitle(it) },
            QUESTION_TIME_OPTIONS.indexOf(selectedQuestionTime)
        ) { index ->
            selectedQuestionTime = QUESTION_TIME_OPTIONS[index]
            updateQuestionTimeButton()
        }
    }

    private fun questionTimeTitle(seconds: Int?): String {
        return if (seconds == null) getString(R.string.no_limit) else getString(R.string.seconds_short, seconds)
    }

    private fun updateQuestionTimeButton() {
        binding.questionTimeButton.text = questionTimeTitle(selectedQuestionTime)
    }

    private fun durationTitle(minutes: Int?): String {
        return if (minutes == null) getString(R.string.no_limit) else getString(R.string.minutes_short, minutes)
    }

    private fun updateDurationButton() {
        binding.durationButton.text = durationTitle(selectedDuration)
    }

    private fun updatePlayersCount() {
        binding.playersCountLabel.text = if (playersCount == 1) {
            getString(R.string.players_one)
        } else {
            getString(R.string.players_many, playersCount)
        }
        binding.decreaseButton.isEnabled = playersCount > MIN_PLAYERS
        binding.increaseButton.isEnabled = playersCount < MAX_PLAYERS
    }

    /** Muestra la tarjeta "Continuar partida" solo si hay una partida pausada. */
    private fun loadSavedGame() {
        savedGame = GameStorage.load(this)
        val game = savedGame
        if (game != null) {
            binding.continueSubtitle.text = if (game.players.size == 1) {
                getString(R.string.players_one)
            } else {
                getString(R.string.continue_game_summary, game.players.size, game.currentPlayer.name)
            }
            binding.continueCard.isVisible = true
        } else {
            binding.continueCard.isVisible = false
        }
    }

    private fun startClicked() {
        // Avisamos antes de empezar una partida nueva si hay otra guardada
        if (savedGame != null) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.saved_game_title)
                .setMessage(R.string.saved_game_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.start_new) { _, _ ->
                    GameStorage.delete(this)
                    savedGame = null
                    startNewGame()
                }
                .show()
            return
        }
        startNewGame()
    }

    private fun startNewGame() {
        val timeLimit = selectedDuration?.let { it * 60 }
        startGame(Player.randomPlayers(playersCount), currentPlayerIndex = 0, timeLimit, remainingSeconds = timeLimit, selectedQuestionTime)
    }

    /** Partida en red: los tiempos elegidos se aplican si este dispositivo crea la partida. */
    private fun onlineClicked() {
        val intent = Intent(this, OnlineActivity::class.java)
            .putExtra(OnlineActivity.EXTRA_TIME_LIMIT, selectedDuration?.let { it * 60 } ?: -1)
            .putExtra(OnlineActivity.EXTRA_QUESTION_TIME_LIMIT, selectedQuestionTime ?: -1)
        startActivity(intent)
    }

    private fun continueClicked() {
        val game = savedGame ?: return
        startGame(game.players, game.currentPlayerIndex, game.timeLimit, game.remainingSeconds, game.questionTimeLimit, game.askedQuestions)
    }

    private fun startGame(
        players: List<Player>,
        currentPlayerIndex: Int,
        timeLimit: Int?,
        remainingSeconds: Int?,
        questionTimeLimit: Int?,
        askedQuestions: Map<String, List<String>>? = null
    ) {
        val intent = Intent(this, GameActivity::class.java)
            .putExtra(GameActivity.EXTRA_PLAYERS, GameStorage.encodePlayers(players))
            .putExtra(GameActivity.EXTRA_CURRENT_PLAYER_INDEX, currentPlayerIndex)
            // -1 en los extras significa "sin límite" (los extras no admiten Int nulos)
            .putExtra(GameActivity.EXTRA_TIME_LIMIT, timeLimit ?: -1)
            .putExtra(GameActivity.EXTRA_REMAINING_SECONDS, remainingSeconds ?: -1)
            .putExtra(GameActivity.EXTRA_QUESTION_TIME_LIMIT, questionTimeLimit ?: -1)
            .putExtra(GameActivity.EXTRA_ASKED_QUESTIONS, GameStorage.encodeAskedQuestions(askedQuestions.orEmpty()))
        startActivity(intent)
    }
}
