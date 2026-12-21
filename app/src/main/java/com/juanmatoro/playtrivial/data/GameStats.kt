package com.juanmatoro.playtrivial.data

data class CategoryStats(
    var correct: Int = 0,
    var wrong: Int = 0
) {
    val total: Int
        get() = correct + wrong
}

/** Datos de la partida: respuestas acertadas y falladas por categoría. */
class GameStats {
    private val byCategory: MutableMap<Category, CategoryStats> = mutableMapOf()

    fun register(category: Category, correct: Boolean) {
        val stats = byCategory.getOrPut(category) { CategoryStats() }
        if (correct) {
            stats.correct += 1
        } else {
            stats.wrong += 1
        }
    }

    /** Fija las estadísticas de una categoría (para reconstruirlas desde la partida en red). */
    fun set(category: Category, stats: CategoryStats) {
        byCategory[category] = stats
    }

    fun statsFor(category: Category): CategoryStats {
        return byCategory[category] ?: CategoryStats()
    }

    val totalCorrect: Int
        get() = byCategory.values.sumOf { it.correct }

    val totalWrong: Int
        get() = byCategory.values.sumOf { it.wrong }

    val totalAnswered: Int
        get() = totalCorrect + totalWrong
}
