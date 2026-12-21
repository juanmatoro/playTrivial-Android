package com.juanmatoro.playtrivial.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Socket

/**
 * Una conexión TCP con otro dispositivo: una corrutina lee mensajes y otra los escribe.
 * Las escrituras pasan por un canal, así nunca se mezclan dos mensajes.
 * Los avisos (`onMessage`, `onClosed`) llegan en el hilo principal.
 */
class PeerConnection(
    private val socket: Socket,
    private val scope: CoroutineScope
) {
    private val outbox = Channel<String>(Channel.UNLIMITED)

    @Volatile
    private var closedLocally = false

    fun start(onMessage: suspend (NetworkMessage) -> Unit, onClosed: suspend () -> Unit) {
        // Escritor: envía los mensajes del canal en orden y cierra el socket al terminar
        scope.launch(Dispatchers.IO) {
            try {
                val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
                for (json in outbox) {
                    Framing.write(output, json)
                }
            } catch (e: IOException) {
                // El lector se enterará del cierre
            } finally {
                runCatching { socket.close() }
            }
        }
        // Lector: un mensaje detrás de otro hasta que la conexión se cierra
        scope.launch(Dispatchers.IO) {
            try {
                val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
                while (isActive) {
                    val json = Framing.read(input) ?: break
                    // Los mensajes que no se entienden se ignoran
                    val message = NetworkJson.decode(json) ?: continue
                    withContext(Dispatchers.Main.immediate) { onMessage(message) }
                }
            } catch (e: IOException) {
                // EOF a medias o error de red: se trata como cierre
            }
            val wasClosedLocally = closedLocally
            close()
            if (!wasClosedLocally) {
                withContext(Dispatchers.Main.immediate) { onClosed() }
            }
        }
    }

    fun send(message: NetworkMessage) {
        outbox.trySend(NetworkJson.encode(message))
    }

    /** Envía lo que quede pendiente y cierra. Después de esto no se avisa de `onClosed`. */
    fun close() {
        closedLocally = true
        outbox.close()
        // Desbloquea al lector; el escritor termina de vaciar el canal y cierra también
        runCatching { socket.shutdownInput() }
    }

    /** Cierre inmediato, sin esperar a enviar lo pendiente. */
    fun closeNow() {
        closedLocally = true
        outbox.close()
        runCatching { socket.close() }
    }
}
