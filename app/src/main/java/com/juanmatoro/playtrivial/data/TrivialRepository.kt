package com.juanmatoro.playtrivial.data

import kotlinx.serialization.json.Json

// Las 3 primeras preguntas de cada categoría están obtenidas de https://psicologiaymente.com/cultura/preguntas-trivial
object TrivialRepository {

    /** Preguntas propias más las de Open Trivia DB traducidas (scripts/opentdb del repo de iOS). */
    val questions: List<Question> by lazy { localQuestions + openTriviaQuestions() }

    private val localQuestions: List<Question> = listOf(
        // Geografía
        Question(Category.GEOGRAPHY, "¿Cuál es el río más caudaloso del mundo?",
            listOf("Nilo", "Amazonas", "Yangtsé", "Misisipi"), 1),
        Question(Category.GEOGRAPHY, "¿Cuál es la capital de Brasil?",
            listOf("Río de Janeiro", "São Paulo", "Brasilia", "Salvador"), 2),
        Question(Category.GEOGRAPHY, "¿Qué cordillera separa Europa de Asia?",
            listOf("Los Urales", "Los Alpes", "El Cáucaso", "Los Cárpatos"), 0),
        Question(Category.GEOGRAPHY, "¿Cuál es el océano más grande del mundo?",
            listOf("Atlántico", "Índico", "Pacífico", "Ártico"), 2),
        Question(Category.GEOGRAPHY, "¿Cuál es la capital de Australia?",
            listOf("Sídney", "Melbourne", "Perth", "Canberra"), 3),
        Question(Category.GEOGRAPHY, "¿En qué continente se encuentra Egipto?",
            listOf("África", "Asia", "Europa", "Oceanía"), 0),
        Question(Category.GEOGRAPHY, "¿Cuál es el país más grande de Sudamérica?",
            listOf("Argentina", "Brasil", "Perú", "Colombia"), 1),

        // Arte y Literatura
        Question(Category.ART_AND_LITERATURE, "¿Quién pintó el «Guernica»?",
            listOf("Salvador Dalí", "Joan Miró", "Diego Velázquez", "Pablo Picasso"), 3),
        Question(Category.ART_AND_LITERATURE, "¿Cómo se llama el caballo de Don Quijote?",
            listOf("Babieca", "Rocinante", "Bucéfalo", "Rucio"), 1),
        Question(Category.ART_AND_LITERATURE, "¿Quién escribió «La colmena»?",
            listOf("Camilo José Cela", "Miguel Delibes", "Benito Pérez Galdós", "Pío Baroja"), 0),
        Question(Category.ART_AND_LITERATURE, "¿Quién pintó «La Gioconda»?",
            listOf("Rafael", "Miguel Ángel", "Leonardo da Vinci", "Botticelli"), 2),
        Question(Category.ART_AND_LITERATURE, "¿Quién escribió «Cien años de soledad»?",
            listOf("Mario Vargas Llosa", "Gabriel García Márquez", "Julio Cortázar", "Pablo Neruda"), 1),
        Question(Category.ART_AND_LITERATURE, "¿Quién pintó «Las Meninas»?",
            listOf("Francisco de Goya", "El Greco", "Bartolomé Esteban Murillo", "Diego Velázquez"), 3),
        Question(Category.ART_AND_LITERATURE, "¿Quién escribió «Romeo y Julieta»?",
            listOf("William Shakespeare", "Christopher Marlowe", "Charles Dickens", "Oscar Wilde"), 0),

        // Historia
        Question(Category.HISTORY, "¿En qué año llegó el hombre a la Luna por primera vez?",
            listOf("1965", "1972", "1969", "1959"), 2),
        Question(Category.HISTORY, "¿Quién fue el primer presidente de los Estados Unidos?",
            listOf("Abraham Lincoln", "George Washington", "Thomas Jefferson", "John Adams"), 1),
        Question(Category.HISTORY, "¿En qué isla estuvo confinado Napoleón hasta su muerte?",
            listOf("Elba", "Córcega", "Malta", "Santa Elena"), 3),
        Question(Category.HISTORY, "¿En qué año llegó Cristóbal Colón a América?",
            listOf("1492", "1512", "1488", "1500"), 0),
        Question(Category.HISTORY, "¿En qué año cayó el Muro de Berlín?",
            listOf("1991", "1985", "1989", "1979"), 2),
        Question(Category.HISTORY, "¿Qué civilización construyó Machu Picchu?",
            listOf("Azteca", "Maya", "Olmeca", "Inca"), 3),
        Question(Category.HISTORY, "¿En qué año terminó la Segunda Guerra Mundial?",
            listOf("1944", "1945", "1939", "1950"), 1),

        // Entretenimiento
        Question(Category.ENTERTAINMENT, "¿Quién era el cantante de Queen?",
            listOf("Freddie Mercury", "Brian May", "Mick Jagger", "David Bowie"), 0),
        Question(Category.ENTERTAINMENT, "¿Cómo se llama el personaje de John Travolta en «Grease»?",
            listOf("Tony Manero", "Danny Zuko", "Vincent Vega", "Kenickie"), 1),
        Question(Category.ENTERTAINMENT, "¿Qué grupo cantaba «Smells Like Teen Spirit»?",
            listOf("Pearl Jam", "Metallica", "Nirvana", "Soundgarden"), 2),
        Question(Category.ENTERTAINMENT, "¿Quién dirigió la película «Titanic» (1997)?",
            listOf("Steven Spielberg", "James Cameron", "Ridley Scott", "Christopher Nolan"), 1),
        Question(Category.ENTERTAINMENT, "¿Cómo se llama el fontanero protagonista de los videojuegos de Nintendo?",
            listOf("Luigi", "Wario", "Mario", "Link"), 2),
        Question(Category.ENTERTAINMENT, "¿Qué banda británica formaban John, Paul, George y Ringo?",
            listOf("The Beatles", "The Rolling Stones", "The Who", "Queen"), 0),
        Question(Category.ENTERTAINMENT, "¿Cómo se llama el villano de «El Rey León» (1994)?",
            listOf("Mufasa", "Rafiki", "Zazú", "Scar"), 3),

        // Ciencias y Naturaleza
        Question(Category.SCIENCE, "¿Qué gas de la atmósfera filtra la radiación ultravioleta?",
            listOf("Ozono", "Oxígeno", "Nitrógeno", "Dióxido de carbono"), 0),
        Question(Category.SCIENCE, "¿Cuál es la principal célula del sistema nervioso?",
            listOf("Glóbulo rojo", "Neurona", "Hepatocito", "Osteocito"), 1),
        Question(Category.SCIENCE, "¿A qué planeta pertenecen las lunas Ío, Europa, Ganímedes y Calisto?",
            listOf("Saturno", "Marte", "Neptuno", "Júpiter"), 3),
        Question(Category.SCIENCE, "¿Cuál es el símbolo químico del oro?",
            listOf("Ag", "Au", "Or", "Go"), 1),
        Question(Category.SCIENCE, "¿Cuál es el planeta más cercano al Sol?",
            listOf("Venus", "Marte", "Mercurio", "Tierra"), 2),
        Question(Category.SCIENCE, "¿Cuántos huesos tiene el cuerpo humano adulto?",
            listOf("206", "186", "226", "212"), 0),
        Question(Category.SCIENCE, "¿Qué gas absorben las plantas para realizar la fotosíntesis?",
            listOf("Oxígeno", "Nitrógeno", "Hidrógeno", "Dióxido de carbono"), 3),

        // Deportes y Pasatiempos
        Question(Category.SPORTS, "¿Cada cuántos años se celebran los Juegos Olímpicos de verano?",
            listOf("Cada 2 años", "Cada 4 años", "Cada 5 años", "Cada 3 años"), 1),
        Question(Category.SPORTS, "¿Qué selección ha ganado más Mundiales de fútbol?",
            listOf("Alemania", "Italia", "Argentina", "Brasil"), 3),
        Question(Category.SPORTS, "¿Quién es el único piloto español campeón del mundo de Fórmula 1?",
            listOf("Fernando Alonso", "Carlos Sainz", "Pedro de la Rosa", "Jaime Alguersuari"), 0),
        Question(Category.SPORTS, "¿Cuántos jugadores de cada equipo hay en el campo en un partido de fútbol?",
            listOf("10", "11", "9", "12"), 1),
        Question(Category.SPORTS, "¿En qué ciudad se celebraron los Juegos Olímpicos de 1992?",
            listOf("Atlanta", "Seúl", "Barcelona", "Sídney"), 2),
        Question(Category.SPORTS, "¿Cuántas casillas tiene un tablero de ajedrez?",
            listOf("64", "81", "49", "100"), 0),
        Question(Category.SPORTS, "¿En qué deporte se disputa el torneo de Wimbledon?",
            listOf("Golf", "Pádel", "Críquet", "Tenis"), 3),
    )

    /**
     * Preguntas de Open Trivia DB (https://opentdb.com, CC BY-SA 4.0) traducidas al español.
     * Van en src/main/resources para leerlas sin Context, también en los tests unitarios.
     */
    private fun openTriviaQuestions(): List<Question> {
        val stream = TrivialRepository::class.java.getResourceAsStream("/opentdb_questions.json")
            ?: error("No se encuentra opentdb_questions.json")
        return Json.decodeFromString(stream.bufferedReader().use { it.readText() })
    }

    /** Simula la tirada del dado: devuelve una categoría aleatoria. */
    fun randomCategory(): Category {
        return Category.entries.random()
    }

    /** Todas las preguntas de una categoría. */
    fun questions(category: Category): List<Question> {
        return questions.filter { question ->
            question.category == category
        }
    }

    /**
     * Devuelve una pregunta aleatoria de la categoría indicada, evitando las que ya han salido.
     * Si ya han salido todas las de la categoría, se elige entre todas.
     */
    fun randomQuestion(category: Category, excluding: Set<String> = emptySet()): Question {
        val categoryQuestions = questions(category)
        val notAsked = categoryQuestions.filter { question ->
            question.text !in excluding
        }
        return notAsked.ifEmpty { categoryQuestions }.random()
    }
}
