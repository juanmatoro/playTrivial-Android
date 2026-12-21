package com.juanmatoro.playtrivial.data

import kotlinx.serialization.Serializable

/** Pregunta con 4 respuestas. Es serializable porque el anfitrión la envía por la red. */
@Serializable
data class Question(
    val category: Category,
    val text: String,
    val answers: List<String>,
    val correctAnswer: Int
) {
    fun isCorrect(answerIndex: Int): Boolean {
        return answerIndex == correctAnswer
    }
}
