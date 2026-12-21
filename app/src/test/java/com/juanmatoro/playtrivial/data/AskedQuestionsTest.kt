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
        assertTrue(total > 7) // las 7 propias más las de Open Trivia DB

        val firstRound = (1..total).map { asked.next("🦉 Búho Sabelotodo", category).text }
        assertEquals(total, firstRound.toSet().size) // todas distintas

        val secondRound = (1..total).map { asked.next("🦉 Búho Sabelotodo", category).text }
        assertEquals(total, secondRound.toSet().size) // otra vuelta completa, todas distintas
    }

    @Test
    fun `el historial es por jugador y se guarda y recupera`() {
        val asked = AskedQuestions()
        val a = asked.next("🦉 Búho Sabelotodo", Category.SPORTS).text
        // Las preguntas de otro jugador no se mezclan con su historial
        val withOther = AskedQuestions(asked.toMap())
        withOther.next("🐙 Pulpo Pensador", Category.SPORTS)
        assertEquals(listOf(a), withOther.toMap()["🦉 Búho Sabelotodo"])
        assertEquals(1, withOther.toMap()["🐙 Pulpo Pensador"]?.size)

        val restored = AskedQuestions(asked.toMap())
        val next = (1..6).map { restored.next("🦉 Búho Sabelotodo", Category.SPORTS).text }
        assertTrue(a !in next) // lo guardado cuenta como ya visto
        assertEquals(6, next.toSet().size)
    }
}
