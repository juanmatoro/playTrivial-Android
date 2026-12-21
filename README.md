# playTrivial · Android 🎲

Juego de preguntas tipo **Trivial** para Android hecho con **Kotlin** y vistas XML (ViewBinding, RecyclerView y Material 3).

Es la versión Android de [playTrivial](https://github.com/juanmatoro/playTrivial) (UIKit + Storyboards): misma funcionalidad, mismas preguntas y la misma estructura, para poder leer las dos apps en paralelo y comparar cómo se resuelve lo mismo en cada plataforma.

El jugador tira un dado que decide la categoría, responde a una pregunta aleatoria de esa categoría y, si acierta, gana el quesito correspondiente. Cuando consigue los seis quesitos, gana la partida.

## Categorías

| Categoría | Color |
|---|---|
| Geografía | Azul |
| Arte y Literatura | Morado |
| Historia | Amarillo |
| Entretenimiento | Rosa |
| Ciencias y Naturaleza | Verde |
| Deportes y Pasatiempos | Naranja |

## Requisitos

- Android Studio reciente (el proyecto usa Android Gradle Plugin 9.4 y Gradle 9.6).
- Android SDK 37 (`compileSdk`/`targetSdk`). La app funciona desde **Android 11** (API 30).

## Cómo ejecutarla

1. Abre la carpeta del proyecto en Android Studio (**File › Open**).
2. Espera a que termine la sincronización de Gradle.
3. Elige un emulador o un dispositivo y pulsa **Run ▶**.

Desde la terminal:

```sh
./gradlew installDebug
```

## Estructura del proyecto

```
app/src/main/
├── java/com/juanmatoro/playtrivial/
│   ├── data/
│   │   ├── Category.kt            // Las 6 categorías: nombre, color e icono
│   │   ├── Question.kt            // Modelo de pregunta
│   │   ├── GameStats.kt           // Datos de la partida: aciertos y fallos por categoría
│   │   ├── GameStorage.kt         // Guardar, cargar y borrar la partida (SharedPreferences)
│   │   ├── Player.kt              // Jugador: nombre, quesitos y estadísticas
│   │   └── TrivialRepository.kt   // Banco de preguntas y funciones aleatorias
│   ├── ui/
│   │   ├── PlayersActivity.kt     // Selección del número de jugadores
│   │   ├── GameActivity.kt        // Pantalla de juego
│   │   ├── VictoryActivity.kt     // Pantalla de victoria
│   │   ├── AnswerAdapter.kt       // Lista de respuestas (equivale a AnswerViewCell)
│   │   └── StatsAdapter.kt        // Estadísticas por jugador y categoría (equivale a CategoryStatsViewCell)
│   └── utils/
│       └── ViewStyles.kt          // Extensiones para círculos y cápsulas
└── res/
    ├── layout/                    // Las tres pantallas y las filas de las listas
    ├── menu/                      // Acción «Salir» de la barra del juego
    ├── drawable/                  // Iconos de Material (dado, categorías, trofeo…)
    └── values/                    // Textos, colores, tema y medidas
```

## Equivalencias con la app de iOS

| iOS (UIKit) | Android (Kotlin) |
|---|---|
| `UIViewController` + Storyboard | `Activity` + layout XML con ViewBinding |
| `UINavigationController` y segues | `Intent` entre Activities (`startActivity`, `registerForActivityResult`) |
| `UITableView` + `UITableViewCell` | `RecyclerView` + `Adapter` + `ViewHolder` |
| `UIAlertController` | `MaterialAlertDialogBuilder` |
| `UIStepper` | Dos botones − / + |
| `Codable` + `JSONEncoder` | Gson |
| `UserDefaults` | `SharedPreferences` |
| SF Symbols | Vector drawables de Material Icons |
| `UIButton` con `menu` | `MaterialButton` + `PopupMenu` |
| `Task` + `Task.sleep` | Corrutina en `lifecycleScope` + `delay` |
| `.systemBlue`, `.systemGreen`… | Los mismos colores en `colors.xml` |

---

## Construcción paso a paso

### Paso 1 · Crear el proyecto y organizar paquetes

1. En Android Studio: **File ▸ New ▸ New Project ▸ Empty Views Activity**, con lenguaje **Kotlin**.
2. Creamos los paquetes `data`, `ui` y `utils`. Así separamos modelo, pantallas y utilidades igual que en iOS.
3. Activamos **ViewBinding** en `app/build.gradle.kts`: genera una clase por cada layout con referencias tipadas a sus vistas, el equivalente a los `@IBOutlet`.
4. Añadimos la dependencia de **Gson** para convertir los modelos a JSON (lo que en iOS hace `Codable`).

### Paso 2 · Modelo de datos

**`Category`** es un `enum class` con tres propiedades por caso: `displayName`, `colorRes` (recurso de color) e `iconRes` (vector drawable). El `ordinal` (0…5) hace el papel del `rawValue` de Swift y se usa para identificar los quesitos.

```kotlin
enum class Category(val displayName: String, @ColorRes val colorRes: Int, @DrawableRes val iconRes: Int) {
    GEOGRAPHY("Geografía", R.color.category_geography, R.drawable.ic_globe),
    ART_AND_LITERATURE("Arte y Literatura", R.color.category_art, R.drawable.ic_palette),
    // ...
}
```

**`Question`** es una `data class` con la categoría, el texto, las respuestas y el índice de la correcta:

```kotlin
data class Question(val category: Category, val text: String, val answers: List<String>, val correctAnswer: Int) {
    fun isCorrect(answerIndex: Int) = answerIndex == correctAnswer
}
```

### Paso 3 · Banco de preguntas y funciones aleatorias

`TrivialRepository` es un `object` (singleton) con las mismas 42 preguntas de la app de iOS (7 por categoría, 4 respuestas cada una). Las 3 primeras de cada categoría están sacadas de [psicologiaymente.com](https://psicologiaymente.com/cultura/preguntas-trivial).

```kotlin
/** Simula la tirada del dado: devuelve una categoría aleatoria. */
fun randomCategory(): Category = Category.entries.random()

/** Devuelve una pregunta aleatoria de la categoría indicada. */
fun randomQuestion(category: Category): Question =
    questions.filter { it.category == category }.random()
```

### Paso 4 · Diseñar la pantalla de juego

En `activity_game.xml`, un `LinearLayout` vertical con:

- Una **MaterialToolbar** con el título «Trivial» y la acción «Salir» (`menu_game.xml`).
- **Indicador de quesitos**: una fila con 6 `View` de 40×40 dp. Cada vista tiene un `tag` de 0 a 5 que coincide con el `ordinal` de su `Category`.
- **Etiqueta de categoría** en forma de cápsula con un `ImageView` y un `TextView`. En gris con «Sin categoría» antes de tirar, y rellena del color de la categoría después.
- **Texto de la pregunta**.
- **RecyclerView** de respuestas, con la fila `item_answer.xml`.
- **Botón «Tirar dado»** con el icono de un dado.

### Paso 5 · Estilos reutilizables

`ViewStyles.kt` añade extensiones a `View` que dibujan la forma con un `GradientDrawable`: `setCircle(fillColor, strokeColor, strokeWidthDp)` para los quesitos y `setCapsule(fillColor)` para la etiqueta de categoría y la barra de color de las estadísticas. Las tarjetas redondeadas con borde se hacen directamente con `MaterialCardView` (`cardCornerRadius`, `strokeWidth`, `strokeColor`).

### Paso 6 · Lista de respuestas

`AnswerAdapter` sustituye al `UITableViewDataSource` + `AnswerViewCell`. Guarda la pregunta y la respuesta elegida, y en `onBindViewHolder` pinta cada tarjeta: si ya se ha respondido, la correcta en **verde** y la elegida, si es incorrecta, en **rojo**.

```kotlin
fun configure(answer: String, @ColorInt highlightColor: Int?) {
    binding.answerLabel.text = answer
    if (highlightColor != null) {
        binding.cardView.setCardBackgroundColor(highlightColor)
        binding.answerLabel.setTextColor(Color.WHITE)
    } else { /* colores del tema */ }
}
```

### Paso 7 · Lógica del juego (`GameActivity`)

La Activity guarda el estado de la partida:

```kotlin
private var players: List<Player>
private var currentPlayerIndex = 0
private var currentQuestion: Question? = null
private var selectedAnswer: Int? = null
```

**Tirar el dado:** obtiene una categoría y una pregunta aleatorias, actualiza la etiqueta de categoría, muestra la pregunta y pasa las respuestas al adaptador. El botón se desactiva hasta responder.

**Seleccionar una respuesta:** el adaptador avisa con un *callback* y `checkAnswer(index)`:

1. Comprueba si la respuesta es correcta con `question.isCorrect()`.
2. Registra el acierto o fallo en las estadísticas del jugador y, si es correcta y aún no tenía ese quesito, lo añade a `wonCategories` y actualiza el indicador.
3. Avisa del resultado con un `MaterialAlertDialogBuilder` (no se puede cerrar tocando fuera, como el `UIAlertController`). Si ha fallado, le dice cuál era la respuesta correcta.
4. Al pulsar «Continuar»: si ya tiene los 6 quesitos abre la pantalla de victoria; si ha acertado vuelve a tirar; si ha fallado, pasa el turno.

**Indicador de quesitos:** cada vista se identifica por su `tag`. Si el quesito está ganado se rellena con el color de la categoría; si no, solo se dibuja el borde.

```kotlin
if (currentPlayer.wonCategories.contains(category)) {
    cheeseView.setCircle(fillColor = color, strokeColor = color, strokeWidthDp = 0f)
} else {
    cheeseView.setCircle(fillColor = null, strokeColor = color, strokeWidthDp = 2f)
}
```

Como al girar la pantalla Android recrea la Activity por defecto, en el manifest declaramos `configChanges` para que la partida en curso (y la alerta abierta) no se pierda.

### Paso 8 · Pantalla de victoria

`VictoryActivity` muestra un trofeo, «¡Has ganado!» y el botón **«Jugar de nuevo»**. En lugar de un *segue* modal con un *closure*, el juego la abre con `registerForActivityResult`, y al volver reinicia la partida con `resetGame()`:

```kotlin
private val victoryLauncher = registerForActivityResult(StartActivityForResult()) {
    resetGame()
}
```

### Paso 9 · Datos de la partida

`CategoryStats` cuenta aciertos y fallos de una categoría, y `GameStats` las agrupa en un `MutableMap<Category, CategoryStats>` con `register(category, correct)`, `statsFor(category)` y los totales.

La pantalla de victoria muestra una línea de resumen («13 preguntas · 12 acertadas · 1 fallada», con un pequeño método `plural()`) y una lista con una fila por categoría (`item_category_stats.xml`): barra de color, nombre y contadores ✓ (verde) y ✗ (rojo).

### Paso 10 · Multijugador por turnos

De 1 a 6 jugadores se turnan en el mismo dispositivo: **si aciertas, sigues tirando; si fallas, el turno pasa al siguiente**. Gana el primero que consigue los 6 quesitos.

- `Player` guarda `name`, `wonCategories` y `stats`, y la propiedad `hasWon`.
- `PlayersActivity` («Nueva partida») es la pantalla inicial: dos botones − / + eligen el número de jugadores y «Empezar partida» abre el juego pasándole los jugadores por el `Intent` (como JSON).
- En `GameActivity`, `startTurn()` pone en la barra «Turno de …» y muestra los quesitos del jugador en turno; `nextTurn()` avanza con `(currentPlayerIndex + 1) % players.size`.
- La pantalla de victoria recibe a todos los jugadores y al ganador. `StatsAdapter` aplana en una sola lista las secciones (`RecyclerView` no tiene secciones como `UITableView`): una cabecera por jugador, con el ganador primero, y debajo sus 6 categorías.

### Paso 11 · Salir y guardar la partida

La barra del juego no tiene botón «atrás», sino la acción **«Salir»**, y el gesto «atrás» del sistema se intercepta con `onBackPressedDispatcher` para mostrar las mismas opciones:

- **Guardar y salir**, **Salir sin guardar** (en rojo) y **Seguir jugando**.
- Si hay una pregunta sin responder, la opción de guardar no aparece.

`GameStorage` guarda un `SavedGame` (jugadores y turno) en **SharedPreferences** como JSON con Gson, así que se conserva aunque se cierre la app. En `PlayersActivity.onResume()` se comprueba si hay partida guardada y se muestra la tarjeta **«Continuar partida»** con un resumen («2 jugadores · Turno de …»). Si se pulsa «Empezar partida» habiendo una guardada, se pide confirmación antes de borrarla.

La partida guardada se borra al ganar, al salir sin guardar y al empezar una partida nueva.

### Paso 12 · Nombres divertidos para los jugadores

Cada jugador recibe al azar un nombre de animal sabio con su emoji («🦉 Búho Sabelotodo», «🐙 Pulpo Pensador»…) con `Player.randomPlayers(count)`. El máximo de jugadores es `Player.funNames.size`, así que nunca se repiten.

### Paso 13 · Tiempo máximo de la partida

Para que las partidas no se alarguen, en **Nueva partida** se puede elegir una duración máxima: Sin límite, 10, 15, 20, 30, 45 o 60 minutos.

**Selector de duración.** Un `MaterialButton` que muestra la opción elegida y abre un `PopupMenu` con las opciones marcables (el equivalente al `UIButton` con `menu` de iOS):

```kotlin
val DURATION_OPTIONS: List<Int?> = listOf(null, 10, 15, 20, 30, 45, 60)

DURATION_OPTIONS.forEachIndexed { index, minutes ->
    popup.menu.add(0, index, index, durationTitle(minutes)).apply {
        isCheckable = true
        isChecked = minutes == selectedDuration
    }
}
```

**Cuenta atrás.** `GameActivity` guarda `timeLimit` y `remainingSeconds`, en segundos (`null` = sin límite), y muestra arriba un reloj «⏱ M:SS» que se pone en rojo en el último minuto. El reloj es una corrutina ligada al ciclo de vida que descuenta un segundo cada vez:

```kotlin
timerJob = lifecycleScope.launch {
    while (isActive) {
        delay(1_000)
        timerTick()
    }
}
```

- Empieza en `onStart()` y se para en `onStop()`. Así el reloj no corre mientras la partida está guardada ni en la pantalla final.
- Al guardar, `SavedGame` incluye `timeLimit` y `remainingSeconds`, y al continuar se sigue desde el tiempo que quedaba. Los valores viajan a `GameActivity` como extras del `Intent` (con `-1` para «sin límite», porque los extras no admiten enteros nulos).

**Fin por tiempo.** Cuando el reloj llega a 0:00:

- Si hay una pregunta sin responder o una alerta abierta, se espera a que se cierre. Para saber si hay una alerta abierta guardamos el `AlertDialog` actual en `currentDialog` (lo que en iOS es `presentedViewController`). Ya no se puede guardar ni volver a tirar.
- La partida termina con `finishIfTimeIsUp()`: borra la partida guardada y abre la pantalla final.
- **Gana quien tenga más aciertos**. Si empatan, gana quien tenga más quesitos, y si siguen empatados es empate. La clasificación la calcula `Player.ranking()`.
- La pantalla final muestra «⏰ ¡Se acabó el tiempo!» y, por ejemplo, «Gana 🐢 Tortuga Erudita con 3 aciertos».
- «Jugar de nuevo» reinicia la partida con el tiempo completo.

### Paso 14 · Tiempo por pregunta

Además del tiempo de la partida, se puede limitar el tiempo para **responder cada pregunta**: Sin límite, 30, 45, 60 o 90 segundos. En **Nueva partida** hay un segundo desplegable, «⏳ Tiempo por pregunta», construido con el mismo `showOptionsMenu()` que el de la duración.

**Cuenta atrás de la pregunta.** `GameActivity` guarda `questionTimeLimit` y `questionRemainingSeconds`. Al tirar el dado empieza la cuenta atrás y se muestra bajo la categoría un reloj «⏳ N s» que se pone en rojo en los últimos 10 segundos. El mismo `timerJob` sirve para los dos relojes: en cada tick descuenta primero el de la pregunta y luego el de la partida.

```kotlin
private fun questionTimerTick() {
    val seconds = questionRemainingSeconds ?: return
    if (!isQuestionPending) return
    questionRemainingSeconds = (seconds - 1).coerceAtLeast(0)
    updateQuestionTimerLabel()

    // Si se agota, cuenta como fallo (esperando a que se cierre cualquier alerta abierta)
    if (questionRemainingSeconds == 0 && !isDialogShowing) {
        checkAnswer(null)
    }
}
```

**Si se agota el tiempo**, `checkAnswer(null)` marca la pregunta como fallada: `selectedAnswer` pasa a `-1`, así la respuesta correcta se ve en verde pero ninguna en rojo. La alerta dice «⏳ ¡Tiempo agotado!» con la respuesta correcta y el turno pasa al siguiente jugador.

El límite por pregunta también se guarda en `SavedGame` (`questionTimeLimit`) y se recupera al continuar la partida.

---

## Cómo jugar

1. En **Nueva partida**, elige el número de jugadores (de 1 a 6) y, si quieres, una **duración máxima** de la partida (hasta 60 min) y un **tiempo por pregunta** (hasta 90 s). Pulsa **Empezar partida**.
2. El jugador en turno pulsa **Tirar dado** para obtener una categoría y una pregunta.
3. Toca la respuesta que creas correcta. Si hay tiempo por pregunta y se agota, cuenta como fallo.
4. Si aciertas, ganas el quesito de esa categoría (si no lo tenías ya) y **vuelves a tirar**. Si fallas, el turno pasa al siguiente jugador.
5. El primero en conseguir los **6 quesitos** gana la partida. Si se acaba el tiempo antes, gana quien tenga **más aciertos**.
6. En la pantalla final verás cuántas preguntas ha acertado y fallado cada jugador en cada categoría.
7. Con **Salir** puedes abandonar la partida, guardándola para continuarla más tarde o sin guardar.

## Próximos pasos

- Evitar que se repitan preguntas ya respondidas.
- Guardar un histórico de partidas.
- Guardar automáticamente después de cada respuesta.
- Permitir escribir el nombre de cada jugador.
- Hacerlo online: partidas multijugador entre varios dispositivos.
