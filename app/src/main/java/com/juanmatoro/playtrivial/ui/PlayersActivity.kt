package com.juanmatoro.playtrivial.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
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
        private const val STATE_PLAYERS_COUNT = "playersCount"
    }

    private lateinit var binding: ActivityPlayersBinding

    private var savedGame: SavedGame? = null
    private var playersCount = MIN_PLAYERS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityPlayersBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.appBar.updatePadding(top = bars.top, left = bars.left, right = bars.right)
            binding.content.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
            insets
        }

        playersCount = savedInstanceState?.getInt(STATE_PLAYERS_COUNT) ?: MIN_PLAYERS
        updatePlayersCount()

        binding.decreaseButton.setOnClickListener {
            playersCount = (playersCount - 1).coerceAtLeast(MIN_PLAYERS)
            updatePlayersCount()
        }
        binding.increaseButton.setOnClickListener {
            playersCount = (playersCount + 1).coerceAtMost(MAX_PLAYERS)
            updatePlayersCount()
        }
        binding.startButton.setOnClickListener { startClicked() }
        binding.continueCard.setOnClickListener { continueClicked() }
    }

    override fun onResume() {
        super.onResume()
        // Se comprueba cada vez que volvemos a esta pantalla (al pausar, salir o ganar)
        loadSavedGame()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_PLAYERS_COUNT, playersCount)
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
                    startGame(Player.randomPlayers(playersCount), currentPlayerIndex = 0)
                }
                .show()
            return
        }
        startGame(Player.randomPlayers(playersCount), currentPlayerIndex = 0)
    }

    private fun continueClicked() {
        val game = savedGame ?: return
        startGame(game.players, game.currentPlayerIndex)
    }

    private fun startGame(players: List<Player>, currentPlayerIndex: Int) {
        val intent = Intent(this, GameActivity::class.java)
            .putExtra(GameActivity.EXTRA_PLAYERS, GameStorage.encodePlayers(players))
            .putExtra(GameActivity.EXTRA_CURRENT_PLAYER_INDEX, currentPlayerIndex)
        startActivity(intent)
    }
}
