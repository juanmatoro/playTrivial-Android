package com.juanmatoro.playtrivial.data

data class Player(
    val name: String,
    val wonCategories: MutableSet<Category> = mutableSetOf(),
    val stats: GameStats = GameStats()
) {
    val hasWon: Boolean
        get() = wonCategories.size == Category.entries.size

    companion object {
        // Nombres divertidos (con su emoji) que se reparten al azar entre los jugadores
        val funNames = listOf(
            "🦉 Búho Sabelotodo",
            "🐙 Pulpo Pensador",
            "🦊 Zorro Listillo",
            "🐢 Tortuga Erudita",
            "🦄 Unicornio Curioso",
            "🐧 Pingüino Preguntón"
        )

        /** Ordena a los jugadores por aciertos y, en caso de empate, por quesitos. */
        fun ranking(players: List<Player>): List<Player> {
            return players.sortedWith(
                compareByDescending<Player> { it.stats.totalCorrect }
                    .thenByDescending { it.wonCategories.size }
            )
        }

        /** Crea los jugadores de una partida nueva con nombres aleatorios sin repetir. */
        fun randomPlayers(count: Int): List<Player> {
            return funNames.shuffled().take(count).map { name ->
                Player(name = name)
            }
        }
    }
}
