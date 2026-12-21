package com.juanmatoro.playtrivial.data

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
