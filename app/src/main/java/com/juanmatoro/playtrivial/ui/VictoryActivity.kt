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
        const val EXTRA_PLAYERS = "players"
        const val EXTRA_IS_TIME_UP = "isTimeUp"
        // En la partida en red no se puede repetir: el botón vuelve al inicio
        const val EXTRA_ONLINE = "online"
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
        // true si la partida ha terminado porque se acabó el tiempo
        val isTimeUp = intent.getBooleanExtra(EXTRA_IS_TIME_UP, false)
        if (intent.getBooleanExtra(EXTRA_ONLINE, false)) {
            binding.playAgainButton.setText(R.string.back_to_start)
            binding.playAgainButton.setIconResource(R.drawable.ic_home)
        }

        // Clasificación: primero el ganador y después el resto por aciertos
        val sortedPlayers = Player.ranking(players).toMutableList()
        // Si alguien ha conseguido los 6 quesitos, es el ganador aunque tenga menos aciertos
        val champion = sortedPlayers.indexOfFirst { it.hasWon }
        if (champion >= 0) {
            sortedPlayers.add(0, sortedPlayers.removeAt(champion))
        }
        val winner = sortedPlayers[0]

        if (isTimeUp) {
            binding.titleLabel.text = getString(R.string.time_up_title)
            val correct = plural(winner.stats.totalCorrect, "acierto", "aciertos")
            val cheeses = plural(winner.wonCategories.size, "quesito", "quesitos")
            binding.subtitleLabel.text = when {
                players.size == 1 -> getString(R.string.time_up_single_subtitle, correct, cheeses)
                isDraw(sortedPlayers) -> getString(R.string.time_up_draw_subtitle)
                else -> getString(R.string.time_up_winner_subtitle, winner.name, correct)
            }
        } else if (players.size > 1) {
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

    /** Hay empate si los dos primeros tienen los mismos aciertos y quesitos. */
    private fun isDraw(sortedPlayers: List<Player>): Boolean {
        if (sortedPlayers.size < 2) return false
        val first = sortedPlayers[0]
        val second = sortedPlayers[1]
        return first.wonCategories.size == second.wonCategories.size
            && first.stats.totalCorrect == second.stats.totalCorrect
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
