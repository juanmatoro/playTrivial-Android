package com.juanmatoro.playtrivial.ui

import android.os.Bundle
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.juanmatoro.playtrivial.R
import com.juanmatoro.playtrivial.data.GameStorage
import com.juanmatoro.playtrivial.data.Player
import com.juanmatoro.playtrivial.databinding.ActivityVictoryBinding

/** Pantalla de victoria: ganador, resumen de la partida y estadísticas por jugador y categoría. */
class VictoryActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_WINNER_INDEX = "winnerIndex"
        const val EXTRA_PLAYERS = "players"
    }

    private lateinit var binding: ActivityVictoryBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityVictoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val padding = resources.getDimensionPixelSize(R.dimen.screen_padding) + resources.getDimensionPixelSize(R.dimen.screen_padding) / 2
            view.updatePadding(
                top = bars.top + padding,
                left = bars.left + padding,
                right = bars.right + padding,
                bottom = bars.bottom + padding
            )
            insets
        }

        val players = GameStorage.decodePlayers(intent.getStringExtra(EXTRA_PLAYERS).orEmpty())
        val winner = players[intent.getIntExtra(EXTRA_WINNER_INDEX, 0)]

        // Jugadores ordenados para mostrar primero al ganador
        val sortedPlayers = listOf(winner) + players.filter { player ->
            player.name != winner.name
        }

        if (players.size > 1) {
            binding.titleLabel.text = getString(R.string.player_won, winner.name)
            binding.subtitleLabel.text = getString(R.string.player_won_subtitle)
        } else {
            binding.titleLabel.text = getString(R.string.you_won)
            binding.subtitleLabel.text = getString(R.string.you_won_subtitle)
        }

        val totalAnswered = players.sumOf { it.stats.totalAnswered }
        val totalCorrect = players.sumOf { it.stats.totalCorrect }
        val totalWrong = players.sumOf { it.stats.totalWrong }
        binding.summaryLabel.text = listOf(
            plural(totalAnswered, "pregunta", "preguntas"),
            plural(totalCorrect, "acertada", "acertadas"),
            plural(totalWrong, "fallada", "falladas")
        ).joinToString(" · ")

        binding.statsList.adapter = StatsAdapter(sortedPlayers, showHeaders = players.size > 1)

        // La única salida es «Jugar de nuevo» (también con el gesto «atrás»)
        binding.playAgainButton.setOnClickListener { playAgain() }
        onBackPressedDispatcher.addCallback(this) { playAgain() }
    }

    /** Devuelve el número con la palabra en singular o plural según corresponda. */
    private fun plural(count: Int, singular: String, plural: String): String {
        return "$count ${if (count == 1) singular else plural}"
    }

    private fun playAgain() {
        setResult(RESULT_OK)
        finish()
    }
}
