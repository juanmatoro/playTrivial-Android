package com.juanmatoro.playtrivial.net

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener

/**
 * Sala de una partida por internet en Firebase Realtime Database (mismo esquema que la versión iOS).
 *
 * Todo cuelga de rooms/<código>:
 * - hostUid: usuario anónimo del anfitrión. Las reglas impiden crear una sala que ya existe.
 * - broadcast: último mensaje del anfitrión para todos (lobby o snapshot) en JSON. Cada mensaje
 *   sustituye al anterior, así que solo sirve para mensajes que llevan el estado completo.
 * - members/<uid>: el invitado entra escribiendo joinedAt; el anfitrión responde con name o reason.
 * - inbox/<id>: mensajes de los invitados al anfitrión ({from, message}); el anfitrión los borra al leerlos.
 * Si el anfitrión se desconecta, Firebase borra la sala; si se va un invitado, borra su entrada en members.
 *
 * Solo transporta mensajes: la sala de espera y la partida las lleva OnlineSession.
 * Firebase llama a los listeners en el hilo principal.
 */
class FirebaseRoom(private val onLost: (String) -> Unit) {

    companion object {
        private const val MAX_CREATE_ATTEMPTS = 5
        private const val NETWORK_ERROR_MESSAGE =
            "No se ha podido conectar con el servidor de partidas. Comprueba la conexión a internet."
        private const val HOST_LOST_MESSAGE =
            "Se ha perdido la conexión con el anfitrión: ha cerrado la partida o ha salido de la app."
    }

    var code: String = ""
        private set

    private val rooms = FirebaseDatabase.getInstance().getReference("rooms")
    private val room: DatabaseReference
        get() = rooms.child(code)
    private var uid: String? = null
    private var isHost = false
    private var isClosed = false
    private val valueListeners = mutableListOf<Pair<DatabaseReference, ValueEventListener>>()
    private val childListeners = mutableListOf<Pair<DatabaseReference, ChildEventListener>>()

    // MARK: - Anfitrión

    /** Crea la sala con un código al azar; si ese código ya está en uso, las reglas lo rechazan y se prueba otro. */
    fun create(
        firstLobby: NetworkMessage,
        onCreated: () -> Unit,
        onMemberJoined: (uid: String) -> Unit,
        onMemberLeft: (uid: String) -> Unit,
        onMessage: (uid: String, NetworkMessage) -> Unit
    ) {
        isHost = true
        signIn { uid ->
            tryCreate(uid, firstLobby, MAX_CREATE_ATTEMPTS) {
                room.onDisconnect().removeValue()
                watchRoomExists()
                val members = room.child("members")
                observeChildren(members, onAdded = { onMemberJoined(it.key ?: return@observeChildren) },
                    onRemoved = { onMemberLeft(it.key ?: return@observeChildren) })
                observeChildren(room.child("inbox"), onAdded = { snapshot ->
                    snapshot.ref.removeValue()
                    val from = snapshot.child("from").getValue(String::class.java) ?: return@observeChildren
                    val text = snapshot.child("message").getValue(String::class.java) ?: return@observeChildren
                    val message = NetworkJson.decode(text) ?: return@observeChildren
                    onMessage(from, message)
                }, onRemoved = {})
                onCreated()
            }
        }
    }

    private fun tryCreate(uid: String, firstLobby: NetworkMessage, attemptsLeft: Int, onCreated: () -> Unit) {
        code = OnlineSession.randomCode()
        val values = mapOf(
            "hostUid" to uid,
            "createdAt" to ServerValue.TIMESTAMP,
            "broadcast" to NetworkJson.encode(firstLobby)
        )
        room.setValue(values).addOnCompleteListener { task ->
            if (isClosed) return@addOnCompleteListener
            when {
                task.isSuccessful -> onCreated()
                attemptsLeft > 1 -> tryCreate(uid, firstLobby, attemptsLeft - 1, onCreated)
                else -> lost(NETWORK_ERROR_MESSAGE)
            }
        }
    }

    fun acceptMember(uid: String, name: String) {
        room.child("members").child(uid).child("name").setValue(name)
    }

    fun rejectMember(uid: String, reason: String) {
        room.child("members").child(uid).child("reason").setValue(reason)
    }

    fun broadcast(message: NetworkMessage) {
        room.child("broadcast").setValue(NetworkJson.encode(message))
    }

    // MARK: - Invitado

    fun join(
        code: String,
        onName: (String) -> Unit,
        onBroadcast: (NetworkMessage) -> Unit
    ) {
        this.code = code
        signIn { uid ->
            val member = room.child("members").child(uid)
            // Las reglas solo dejan entrar si la sala existe
            member.setValue(mapOf("joinedAt" to ServerValue.TIMESTAMP)).addOnCompleteListener { task ->
                if (isClosed) return@addOnCompleteListener
                if (!task.isSuccessful) {
                    lost("No hay ninguna partida con el código $code.")
                    return@addOnCompleteListener
                }
                member.onDisconnect().removeValue()
                watchRoomExists()
                var hasName = false
                observeValue(member) { snapshot ->
                    val reason = snapshot.child("reason").getValue(String::class.java)
                    val name = snapshot.child("name").getValue(String::class.java)
                    if (reason != null) {
                        lost(reason)
                    } else if (!hasName && name != null) {
                        hasName = true
                        onName(name)
                    }
                }
                observeValue(room.child("broadcast")) { snapshot ->
                    val text = snapshot.getValue(String::class.java) ?: return@observeValue
                    NetworkJson.decode(text)?.let(onBroadcast)
                }
            }
        }
    }

    fun send(message: NetworkMessage) {
        val uid = uid ?: return
        room.child("inbox").push().setValue(mapOf("from" to uid, "message" to NetworkJson.encode(message)))
    }

    // MARK: - Común

    private fun signIn(onSignedIn: (String) -> Unit) {
        FirebaseAuth.getInstance().signInAnonymously().addOnCompleteListener { task ->
            if (isClosed) return@addOnCompleteListener
            val uid = task.result?.user?.uid.takeIf { task.isSuccessful }
            if (uid == null) {
                lost(NETWORK_ERROR_MESSAGE)
                return@addOnCompleteListener
            }
            this.uid = uid
            onSignedIn(uid)
        }
    }

    /** Si la sala desaparece (el anfitrión se ha desconectado), la partida se acaba para todos. */
    private fun watchRoomExists() {
        observeValue(room.child("hostUid")) { snapshot ->
            if (!snapshot.exists()) lost(HOST_LOST_MESSAGE)
        }
    }

    private fun observeValue(reference: DatabaseReference, onChange: (DataSnapshot) -> Unit) {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isClosed) onChange(snapshot)
            }

            override fun onCancelled(error: DatabaseError) {
                lost(NETWORK_ERROR_MESSAGE)
            }
        }
        reference.addValueEventListener(listener)
        valueListeners.add(reference to listener)
    }

    private fun observeChildren(
        reference: DatabaseReference,
        onAdded: (DataSnapshot) -> Unit,
        onRemoved: (DataSnapshot) -> Unit
    ) {
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                if (!isClosed) onAdded(snapshot)
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {
                if (!isClosed) onRemoved(snapshot)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onCancelled(error: DatabaseError) {
                lost(NETWORK_ERROR_MESSAGE)
            }
        }
        reference.addChildEventListener(listener)
        childListeners.add(reference to listener)
    }

    private fun lost(reason: String) {
        if (isClosed) return
        close()
        onLost(reason)
    }

    fun close() {
        if (isClosed) return
        isClosed = true
        for ((reference, listener) in valueListeners) reference.removeEventListener(listener)
        for ((reference, listener) in childListeners) reference.removeEventListener(listener)
        valueListeners.clear()
        childListeners.clear()
        val uid = uid ?: return
        if (code.isEmpty()) return
        if (isHost) room.removeValue() else room.child("members").child(uid).removeValue()
    }
}
