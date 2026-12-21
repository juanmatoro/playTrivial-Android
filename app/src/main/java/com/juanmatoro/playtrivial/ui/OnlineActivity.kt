package com.juanmatoro.playtrivial.ui

import android.content.pm.PackageManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.juanmatoro.playtrivial.R
import com.juanmatoro.playtrivial.databinding.ActivityOnlineBinding
import com.juanmatoro.playtrivial.net.OnlineSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Sala de espera de la partida en red: crear una partida o unirse con un código. */
class OnlineActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TIME_LIMIT = "timeLimit"
        const val EXTRA_QUESTION_TIME_LIMIT = "questionTimeLimit"

        // Permiso de red local de Android 17 (la constante aún no está en androidx.core)
        const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
    }

    private lateinit var binding: ActivityOnlineBinding

    // Ajustes elegidos en "Nueva partida" (se aplican si este dispositivo es el anfitrión)
    private var timeLimit: Int? = null
    private var questionTimeLimit: Int? = null

    private var session: OnlineSession? = null
    private var observeJob: Job? = null

    // Desde Android 17 hace falta permiso de red local; se guarda lo que se iba a hacer
    private var hasStartedGame = false
    private var pendingAction: (() -> Unit)? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingAction
        pendingAction = null
        if (granted) {
            action?.invoke()
        } else {
            showError(getString(R.string.local_network_permission_denied))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityOnlineBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            binding.appBar.updatePadding(top = bars.top, left = bars.left, right = bars.right)
            binding.scroll.updatePadding(left = bars.left, right = bars.right, bottom = maxOf(bars.bottom, ime.bottom))
            insets
        }

        timeLimit = intent.getIntExtra(EXTRA_TIME_LIMIT, -1).takeIf { it >= 0 }
        questionTimeLimit = intent.getIntExtra(EXTRA_QUESTION_TIME_LIMIT, -1).takeIf { it >= 0 }

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.createButton.setOnClickListener { withLocalNetworkPermission { createClicked() } }
        binding.joinButton.setOnClickListener { withLocalNetworkPermission { joinClicked() } }
        binding.startButton.setOnClickListener { startClicked() }
        binding.modeToggle.addOnButtonCheckedListener { _, _, isChecked ->
            if (isChecked) resetLobby()
        }
        binding.codeInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                withLocalNetworkPermission { joinClicked() }
                true
            } else {
                false
            }
        }

        resetLobby()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Al volver atrás desde la sala se cierra la conexión (si la partida no ha empezado)
        if (isFinishing) {
            session?.takeIf { !it.isGameStarted }?.disconnect()
        }
    }

    private fun resetLobby() {
        observeJob?.cancel()
        observeJob = null
        session = null
        setModeEnabled(true)
        binding.createButton.isEnabled = true
        binding.joinButton.isEnabled = true
        binding.codeLayout.isEnabled = true
        binding.codeLabel.isVisible = false
        binding.startButton.isVisible = false
        binding.statusLabel.text = getString(if (isInternet) R.string.online_internet_hint else R.string.online_wifi_hint)
    }

    private val isInternet: Boolean
        get() = binding.modeToggle.checkedButtonId == R.id.internetModeButton

    private fun setModeEnabled(enabled: Boolean) {
        binding.wifiModeButton.isEnabled = enabled
        binding.internetModeButton.isEnabled = enabled
    }

    // MARK: - Permiso de red local

    /** Ejecuta la acción si hay permiso de red local; si no, lo pide primero (Android 17+). Por internet no hace falta. */
    private fun withLocalNetworkPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT < 37 || isInternet) {
            action()
            return
        }
        if (ContextCompat.checkSelfPermission(this, LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED) {
            action()
        } else {
            pendingAction = action
            permissionLauncher.launch(LOCAL_NETWORK_PERMISSION)
        }
    }

    // MARK: - Acciones

    private fun createClicked() {
        val session = OnlineSession.host(this, isInternet)
        configure(session)
        // Por internet, el código llega cuando se ha creado la sala (ver updateLobby)
        binding.statusLabel.text = getString(R.string.creating_game)
        updateLobby()
    }

    private fun joinClicked() {
        val code = binding.codeInput.text?.toString()?.trim().orEmpty()
        if (code.length != 6 || !code.all { it.isDigit() }) {
            showError(getString(R.string.invalid_code))
            return
        }
        hideKeyboard()

        val session = OnlineSession.join(this, code, isInternet)
        configure(session)
        binding.statusLabel.text = getString(R.string.searching_game, code)
    }

    private fun startClicked() {
        val session = session ?: return
        if (!session.isHost || session.players.size < 2) return
        // Los tiempos elegidos en "Nueva partida" valen para todos los jugadores
        session.startGame(timeLimit, questionTimeLimit)
    }

    // MARK: - Sesión

    private fun configure(session: OnlineSession) {
        this.session = session
        setModeEnabled(false)
        binding.createButton.isEnabled = false
        binding.joinButton.isEnabled = false
        binding.codeLayout.isEnabled = false

        observeJob?.cancel()
        observeJob = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { session.lobby.collect { updateLobby() } }
                launch {
                    session.closedReason.collect { reason ->
                        if (reason != null) showError(reason)
                    }
                }
                launch {
                    session.snapshot.collect { snapshot ->
                        // El primer estado de la partida que llega significa que el anfitrión ha empezado
                        if (snapshot != null) goToGame()
                    }
                }
            }
        }
    }

    private fun updateLobby() {
        val session = session ?: return
        val localName = session.localPlayerName ?: return
        // El código puede cambiar si ya había otra partida con el mismo
        if (session.isHost) {
            binding.codeLabel.text = session.code
            binding.codeLabel.isVisible = true
            binding.startButton.isVisible = true
        }

        val names = session.players.map { name ->
            if (name == localName) getString(R.string.player_you, name) else name
        }
        val text = StringBuilder()
        text.append(getString(R.string.lobby_players, names.size, OnlineSession.MAX_PLAYERS))
        for (name in names) text.append('\n').append(name)
        text.append("\n\n")
        if (session.isHost) {
            text.append(getString(R.string.share_code))
            binding.startButton.isEnabled = session.players.size >= 2
        } else {
            text.append(getString(R.string.waiting_for_host))
        }
        binding.statusLabel.text = text
    }

    private fun goToGame() {
        if (hasStartedGame) return
        hasStartedGame = true
        startActivity(Intent(this, OnlineGameActivity::class.java))
    }

    private fun showError(message: String) {
        session?.disconnect()
        resetLobby()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.online_dialog_title)
            .setMessage(message)
            .setPositiveButton(R.string.accept, null)
            .show()
    }

    private fun hideKeyboard() {
        val imm = getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(binding.codeInput.windowToken, 0)
        binding.codeInput.clearFocus()
    }
}
