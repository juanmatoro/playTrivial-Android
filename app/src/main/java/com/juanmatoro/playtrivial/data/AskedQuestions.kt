package com.juanmatoro.playtrivial.data

/**
 * Preguntas que ya le han salido a cada jugador (por nombre), para no repetírselas
 * dentro de la misma partida. Cuando un jugador ha visto todas las de una categoría,
 * ese ciclo vuelve a empezar solo para él. Dos jugadores distintos sí pueden recibir
 * la misma pregunta.
 */
class AskedQuestions(initial: Map<String, Collection<String>> = emptyMap()) {

    private val byPlayer: MutableMap<String, MutableSet<String>> =
        initial.mapValues { it.value.toMutableSet() }.toMutableMap()

    /** Elige una pregunta de la categoría que el jugador todavía no haya visto, y la apunta. */
    fun next(playerName: String, category: Category): Question {
        val asked = byPlayer.getOrPut(playerName) { mutableSetOf() }
        // Si ya le han salido todas las de la categoría, empieza de nuevo con ellas
        val categoryTexts = TrivialRepository.questions(category).map { it.text }
        if (asked.containsAll(categoryTexts)) {
            asked.removeAll(categoryTexts.toSet())
        }
        val question = TrivialRepository.randomQuestion(category, excluding = asked)
        asked.add(question.text)
        return question
    }

    fun clear() {
        byPlayer.clear()
    }

    /** Para guardarlo con la partida. */
    fun toMap(): Map<String, List<String>> = byPlayer.mapValues { it.value.toList() }
}
