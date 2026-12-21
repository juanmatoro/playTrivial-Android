package com.juanmatoro.playtrivial.ui

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.juanmatoro.playtrivial.R
import com.juanmatoro.playtrivial.data.GameStorage
import com.juanmatoro.playtrivial.databinding.ActivityOnlineGameBinding
import com.juanmatoro.playtrivial.net.GameSnapshot
import com.juanmatoro.playtrivial.net.NetworkMessage
import com.juanmatoro.playtrivial.net.OnlineSession
import kotlinx.coroutines.launch

/**
 * Pantalla de juego de la partida en red, igual para el anfitrión y los invitados:
 * pinta el último snapshot de la sesión y envía acciones. En el anfitrión las acciones
 * pasan por la misma lógica que las de los invitados, pero en local.
 */
class OnlineGameActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnlineGameBinding
    private lateinit var session: OnlineSession
    private lateinit var answerAdapter: AnswerAdapter

    private var snapshot: GameSnapshot? = null
    private var isFinished = false
    private var currentDialog: AlertDialog? = null

    private val myName: String?
        get() = session.localPlayerName

    private val isMyTurn: Boolean
        get() = snapshot?.currentPlayer?.name == myName

    // Al salir de la pantalla final se vuelve al inicio
    private val victoryLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        backToStart()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val current = OnlineSession.current
        if (current == null) {
            finish()
            return
        }
        session = current

        enableEdgeToEdge()
        binding = ActivityOnlineGameBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        // Si la pantalla se apaga mientras juega otro, el sistema puede cortar la conexión
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        supportActionBar?.subtitle = getString(R.string.you_are, myName.orEmpty())

        // El padding del layout se conserva y se le suma lo que ocupen las barras del sistema,
        // para que el botón de abajo no quede pegado a la barra de navegación ni tapado por ella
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

        answerAdapter = AnswerAdapter { index -> answerClicked(index) }
        binding.answersList.adapter = answerAdapter
        binding.actionButton.setOnClickListener { actionClicked() }
        onBackPressedDispatcher.addCallback(this) { exitClicked() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { session.snapshot.collect { snapshot -> if (snapshot != null) render(snapshot) } }
                launch { session.closedReason.collect { reason -> if (reason != null) connectionLost(reason) } }
            }
        }
    }

    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menuInflater.inflate(R.menu.menu_game, menu)
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        if (item.itemId == R.id.action_exit) {
            exitClicked()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    // MARK: - Acciones

    private fun actionClicked() {
        val snapshot = snapshot ?: return
        if (!isMyTurn || snapshot.isFinished) return
        if (snapshot.selectedAnswer != null) {
            session.act(NetworkMessage.continueTurn())
        } else if (snapshot.question == null && !snapshot.isTimeUp) {
            session.act(NetworkMessage.rollDice())
        }
    }

    private fun answerClicked(index: Int) {
        val snapshot = snapshot ?: return
        // Solo el jugador en turno puede responder, y solo mientras la pregunta está pendiente
        if (!isMyTurn || !snapshot.isQuestionPending) return
        session.act(NetworkMessage.answer(index))
    }

    private fun exitClicked() {
        if (currentDialog?.isShowing == true) return
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.exit_online_title)
            .setMessage(if (session.isHost) R.string.exit_online_host_message else R.string.exit_online_guest_message)
            .setNegativeButton(R.string.exit) { _, _ -> backToStart() }
            .setPositiveButton(R.string.keep_playing_button, null)
            .setOnDismissListener { currentDialog = null }
            .show()
        currentDialog = dialog
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(ContextCompat.getColor(this, R.color.answer_wrong))
    }

    /** Invitado: el anfitrión ha cerrado la partida o se ha perdido la conexión. */
    private fun connectionLost(reason: String) {
        if (isFinished) return
        isFinished = true
        currentDialog?.dismiss()
        currentDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.game_over_title)
            .setMessage(reason)
            .setCancelable(false)
            .setPositiveButton(R.string.back_to_start) { _, _ -> backToStart() }
            .show()
    }

    private fun backToStart() {
        session.disconnect()
        val intent = Intent(this, PlayersActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        startActivity(intent)
        finish()
    }

    // MARK: - Pintar el estado

    private fun render(snapshot: GameSnapshot) {
        this.snapshot = snapshot
        val current = snapshot.currentPlayer
        val isMyTurn = current.name == myName

        supportActionBar?.title = if (isMyTurn) getString(R.string.your_turn) else getString(R.string.turn_of, current.name)

        val question = snapshot.question
        GameBoard.showCategory(binding.categoryView, binding.categoryImageView, binding.categoryLabel, question?.category)
        binding.questionLabel.text = question?.text ?: waitingText(snapshot)
        answerAdapter.show(question, snapshot.selectedAnswer)
        GameBoard.updateCheeses(binding.cheesesRow, current.toPlayer().wonCategories)

        renderTimers(snapshot)

        binding.resultLabel.text = snapshot.resultMessage
        binding.resultLabel.isVisible = snapshot.resultMessage != null

        // El botón principal sirve para tirar el dado o para continuar tras el resultado
        if (snapshot.selectedAnswer != null && !snapshot.isFinished) {
            binding.actionButton.text = if (isMyTurn) getString(R.string.continue_button) else getString(R.string.waiting_for, current.name)
            binding.actionButton.setIconResource(R.drawable.ic_arrow_circle_right)
            binding.actionButton.isEnabled = isMyTurn
        } else {
            binding.actionButton.text = if (isMyTurn) getString(R.string.roll_dice) else getString(R.string.waiting_for, current.name)
            binding.actionButton.setIconResource(R.drawable.ic_dice)
            binding.actionButton.isEnabled = isMyTurn && question == null && !snapshot.isTimeUp && !snapshot.isFinished
        }

        if (snapshot.isFinished && !isFinished) {
            isFinished = true
            currentDialog?.dismiss()
            goToVictory(snapshot)
        }
    }

    private fun renderTimers(snapshot: GameSnapshot) {
        val seconds = snapshot.remainingSeconds
        binding.timerLabel.isVisible = seconds != null
        if (seconds != null) {
            binding.timerLabel.text = getString(R.string.game_timer, seconds / 60, seconds % 60)
            binding.timerLabel.setTextColor(
                if (seconds <= 60) ContextCompat.getColor(this, R.color.answer_wrong)
                else MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorOnSurface)
            )
        }
        val questionSeconds = snapshot.questionRemainingSeconds
        val showQuestionTimer = questionSeconds != null && snapshot.isQuestionPending
        binding.questionTimerLabel.isVisible = showQuestionTimer
        if (showQuestionTimer) {
            binding.questionTimerLabel.text = getString(R.string.question_timer, questionSeconds)
            binding.questionTimerLabel.setTextColor(
                if (questionSeconds <= 10) ContextCompat.getColor(this, R.color.answer_wrong)
                else MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorOnSurfaceVariant)
            )
        }
    }

    private fun waitingText(snapshot: GameSnapshot): String {
        return if (snapshot.currentPlayer.name == myName) {
            getString(R.string.roll_dice_hint)
        } else {
            getString(R.string.waiting_for_roll, snapshot.currentPlayer.name)
        }
    }

    private fun goToVictory(snapshot: GameSnapshot) {
        val players = snapshot.players.map { it.toPlayer() }
        val intent = Intent(this, VictoryActivity::class.java)
            .putExtra(VictoryActivity.EXTRA_PLAYERS, GameStorage.encodePlayers(players))
            .putExtra(VictoryActivity.EXTRA_IS_TIME_UP, snapshot.isTimeUp && players.none { it.hasWon })
            .putExtra(VictoryActivity.EXTRA_ONLINE, true)
        victoryLauncher.launch(intent)
    }
}
