# Publicar Listillos en Google Play

Guía y textos para la ficha de Google Play. La app se sube como **Android App Bundle** (`.aab`) firmado con la clave de subida. Google firma las versiones que reciben los usuarios (Play App Signing).

## 1. Clave de subida (una sola vez)

1. Genera la clave fuera del repo. El comando te pide dos contraseñas y tus datos:

   ```bash
   "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/keytool" -genkeypair -v \
     -keystore ~/.android/listillos-upload.jks -alias upload \
     -keyalg RSA -keysize 2048 -validity 10000
   ```

2. Copia `keystore.properties.example` como `keystore.properties`, en la raíz del repo, y rellena la ruta y las contraseñas. Ese fichero está en `.gitignore`.
3. Guarda una copia de seguridad de `listillos-upload.jks` y de sus contraseñas. Si se pierden, se puede pedir a Google que cambie la clave de subida, pero es un trámite lento.

## 2. Generar el bundle

```bash
./gradlew bundleRelease
```

El fichero queda en `app/build/outputs/bundle/release/app-release.aab`. Antes de cada subida hay que aumentar `versionCode` en `app/build.gradle.kts`: Play no acepta dos subidas con el mismo número.

## 3. Ficha de la tienda

**Nombre** (máx. 30 caracteres): Listillos

**Descripción breve** (máx. 80):
> Trivial de preguntas para jugar en grupo, en un móvil, por Wi‑Fi o por internet.

**Descripción completa** (máx. 4.000):

> ¿Quién es el más listillo del grupo? Tira el dado, responde y consigue los seis quesitos antes que nadie.
>
> 🎲 Más de 2.100 preguntas en seis categorías: Geografía, Arte y Literatura, Historia, Entretenimiento, Ciencias y Naturaleza, y Deportes y Pasatiempos.
>
> 👥 Juega como prefieras:
> • En un solo móvil, pasándolo por turnos.
> • Cada uno en su móvil, conectados a la misma Wi‑Fi.
> • Cada uno en su móvil, por internet, estéis donde estéis. Uno crea la partida y los demás entran con un código de 6 cifras. Funciona entre Android e iPhone.
>
> ⏱️ Ponle límite a la partida y a cada pregunta para jugar a contrarreloj.
>
> 📊 Consulta tus aciertos y fallos por categoría. No te repetimos preguntas que ya te han salido.
>
> 🦉 Sin cuentas ni registros: cada jugador recibe un nombre divertido, como «Búho Sabelotodo» o «Pulpo Pensador».
>
> Sin anuncios.
>
> Incluye preguntas de Open Trivia DB (opentdb.com), traducidas al español, con licencia CC BY-SA 4.0.

**Categoría:** Juegos > Preguntas y respuestas (Trivia).

**Gráficos:** el icono, el gráfico de funciones y la captura 05 se han declarado en Play como creados o editados con IA, porque el icono está hecho con IA.

| Recurso | Tamaño | Estado |
|---|---|---|
| Icono | 512 × 512 PNG | `icon-512.png` (sale del icono de iOS) |
| Gráfico de funciones | 1024 × 500 PNG o JPG | `feature-graphic.png` |
| Capturas de móvil | mínimo 2, entre 320 y 3840 px | `screenshots/01…06` (1080 × 1920, sacadas del emulador y maquetadas con titular) |

## 4. Contenido de la app (Play Console > Política)

- **Política de privacidad:** https://github.com/juanmatoro/playTrivial-Android/blob/main/PRIVACY.md
- **Anuncios:** la app no contiene anuncios.
- **Acceso a la app:** todas las funciones están disponibles sin restricciones.
- **Público objetivo:** a partir de 13 años, sin estar dirigida a niños.
- **Clasificación de contenido:** cuestionario IARC, categoría «Juego». No tiene violencia, sexo, lenguaje malsonante, drogas ni apuestas. Tiene interacción entre usuarios, pero sin chat: solo se comparten el código y los nombres que asigna la app.
- **Seguridad de los datos** (propuesta, revísala antes de enviarla):
  - ¿Recoge o comparte datos? Sí, los recoge; no los comparte.
  - Tipo: «IDs de dispositivo u otros IDs» (el identificador anónimo de Firebase). Su finalidad es la funcionalidad de la app. No es opcional para jugar por internet, sí para el resto.
  - Datos cifrados en tránsito: sí.
  - Eliminación: los identificadores se borran solos a los 30 días y las partidas al cerrarse. Se puede indicar que no hay forma de pedir la eliminación porque no hay cuenta.
- **Aplicación de noticias / gubernamental / COVID / financiera:** no.

## 5. Prueba cerrada (cuentas personales nuevas)

Las cuentas personales creadas después de noviembre de 2023 necesitan una **prueba cerrada con al menos 12 testers que la mantengan durante 14 días seguidos** antes de pedir el acceso a producción.

1. Play Console > Pruebas > Prueba cerrada > crear la pista y subir el `.aab`.
2. Añadir a los testers: una lista de correos o un grupo de Google.
3. Compartir el enlace de participación. Cada tester se apunta y se instala la app desde Play.
4. Pasados 14 días, se solicita el acceso a producción respondiendo el cuestionario sobre la prueba.
