package com.juanmatoro.playtrivial.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

class FramingTest {

    @Test
    fun `el prefijo de 4 bytes cuenta bytes UTF-8, no caracteres`() {
        val json = """{"type":"welcome","playerName":"🐙 Pulpo Pensador"}"""
        val frame = Framing.encode(json)
        val utf8Length = json.toByteArray(Charsets.UTF_8).size
        // El emoji ocupa 4 bytes en UTF-8 y solo 2 "caracteres" (pares sustitutos) en UTF-16
        assertEquals(json.length + 2, utf8Length)
        assertArrayEquals(byteArrayOf(0, 0, (utf8Length shr 8).toByte(), (utf8Length and 0xFF).toByte()), frame.copyOfRange(0, 4))
        assertEquals(4 + utf8Length, frame.size)
    }

    @Test
    fun `escribe y lee varios mensajes seguidos del mismo flujo`() {
        val messages = listOf("""{"type":"hello"}""", """{"type":"lobby","players":["🦉 Búho Sabelotodo","🦄 Unicornio Curioso"]}""")
        val buffer = ByteArrayOutputStream()
        val output = DataOutputStream(buffer)
        messages.forEach { Framing.write(output, it) }

        // Los dos mensajes llegan en el mismo paquete: se leen uno detrás de otro
        val input = DataInputStream(ByteArrayInputStream(buffer.toByteArray()))
        assertEquals(messages[0], Framing.read(input))
        assertEquals(messages[1], Framing.read(input))
        assertNull(Framing.read(input)) // cierre limpio
    }

    @Test
    fun `rechaza longitudes fuera de rango`() {
        val tooBig = DataInputStream(ByteArrayInputStream(byteArrayOf(0x7F, 0, 0, 0)))
        assertThrows(IOException::class.java) { Framing.read(tooBig) }
        val zero = DataInputStream(ByteArrayInputStream(byteArrayOf(0, 0, 0, 0)))
        assertThrows(IOException::class.java) { Framing.read(zero) }
    }

    @Test
    fun `un mensaje cortado a medias es un error, no un mensaje vacio`() {
        val frame = Framing.encode("""{"type":"hello"}""").copyOfRange(0, 10)
        assertThrows(IOException::class.java) { Framing.read(DataInputStream(ByteArrayInputStream(frame))) }
    }
}
