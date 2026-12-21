package com.juanmatoro.playtrivial.net

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException

/**
 * Formato en el cable: 4 bytes con la longitud N (entero sin signo, big-endian)
 * seguidos de N bytes de JSON en UTF-8. N cuenta bytes, no caracteres.
 */
object Framing {

    /** Tope de seguridad: un mensaje de la partida nunca ocupa tanto. */
    const val MAX_LENGTH = 1_000_000

    fun encode(json: String): ByteArray {
        val body = json.toByteArray(Charsets.UTF_8)
        val length = body.size
        return ByteArray(4 + length).also { frame ->
            frame[0] = (length ushr 24).toByte()
            frame[1] = (length ushr 16).toByte()
            frame[2] = (length ushr 8).toByte()
            frame[3] = length.toByte()
            body.copyInto(frame, 4)
        }
    }

    @Throws(IOException::class)
    fun write(output: DataOutputStream, json: String) {
        val body = json.toByteArray(Charsets.UTF_8)
        output.writeInt(body.size)
        output.write(body)
        output.flush()
    }

    /**
     * Lee el siguiente mensaje. Devuelve null si la conexión se ha cerrado limpiamente
     * y lanza IOException si la longitud no es válida o se corta a medias.
     */
    @Throws(IOException::class)
    fun read(input: DataInputStream): String? {
        val length = try {
            input.readInt()
        } catch (e: EOFException) {
            return null
        }
        if (length <= 0 || length > MAX_LENGTH) {
            throw IOException("Longitud de mensaje no válida: $length")
        }
        val body = ByteArray(length)
        input.readFully(body)
        return String(body, Charsets.UTF_8)
    }
}
