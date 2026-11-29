# Nexos Zombies

Survival 2D estilo Vampire Survivors: esquiva hordas de zombies con auto-ataque,
recoge gemas, sube de nivel y elige mejoras. Hecho en Kotlin + Compose.

## Jugar

Arrastra el dedo para moverte (joystick flotante). El ataque es automático:
acércate a los zombies y tus balas hacen el resto. Sobrevive lo más que puedas.

- 3 tipos de zombie (normal, rápido, tanque) con dificultad creciente.
- 8 mejoras acumulables: daño, cadencia, vida, velocidad, imán, proyectiles,
  perforación y regeneración.
- Récords locales de tiempo y zombies.

## Compilar

- Lógica: `./gradlew :sim:test` (JVM puro, corre en cualquier PC).
- APK: lo compila el CI al pushear a `main` (artifact `nexos-zombies-apk`).

Stack: AGP 8.5.2 + Kotlin 2.0.20 + Compose BOM 2024.09.00, minSdk 26.
Sin permisos, sin internet.
