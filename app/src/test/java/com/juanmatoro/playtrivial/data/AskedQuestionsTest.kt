package com.juanmatoro.playtrivial.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AskedQuestionsTest {

    @Test
    fun `no repite preguntas al mismo jugador hasta agotar la categoria, y luego vuelve a empezar`() {
        val asked = AskedQuestions()
        val category = Category.HISTORY
        val total = TrivialRepository.questions(category).size
        assertEquals(7, total)

        val firstRound = (1..total).map { asked.next("🦉 Búho Sabelotodo", category).text }
        assertEquals(total, firstRound.toSet().size) // 7 distintas

        val secondRound = (1..total).map { asked.next("🦉 Búho Sabelotodo", category).text }
        assertEquals(total, secondRound.toSet().size) // otras 7 distintas
    }

    @Test
    fun `el historial es por jugador y se guarda y recupera`() {
        val asked = AskedQuestions()
        val a = asked.next("🦉 Búho Sabelotodo", Category.SPORTS).text
        // Otro jugador puede recibir la misma pregunta: su historial está vacío
        val others = (1..20).map { AskedQuestions(asked.toMap()).next("🐙 Pulpo Pensador", Category.SPORTS).text }
        assertTrue(others.contains(a) || others.toSet().size == 7)

        val restored = AskedQuestions(asked.toMap())
        val next = (1..6).map { restored.next("🦉 Búho Sabelotodo", Category.SPORTS).text }
        assertTrue(a !in next) // lo guardado cuenta como ya visto
        assertEquals(6, next.toSet().size)
    }
}
