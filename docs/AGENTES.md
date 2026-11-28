# Trabajo con agentes de IA

Registro de cada tarea hecha con un agente de IA: qué se le pidió, qué se aceptó de lo que propuso
y qué se cambió. La sesión completa de cada tarea queda guardada por **Entire** junto a su commit.

Las nuevas filas van al final.

| Fecha | Persona | Agente | Tarea | Qué se aceptó | Qué se cambió |
|---|---|---|---|---|---|
| 2026-11-28 | Ivan | Claude Code (Opus 5.5) en IntelliJ | Esqueleto del backend: Gradle con `shared` (KMP jvm + js) y `server` (Ktor), `.env` con dotenv, JSON, CORS, Tiger con Exposed + HikariCP + Flyway, `/api/health` y `/api/health/db`, configuración de ejecución y `requests.http` | Plan de archivos y versiones (Gradle 9.9.3, Kotlin 2.4.21, Ktor 3.6.2…); `GEMINI_API_KEY` y `DATABASE_URL` obligatorias, el resto con valores por defecto; pool de 5; arrancar aunque la base de datos no responda; paquetes `cocina.*` | Pedido por Ivan: URL-decode del usuario y la contraseña de `DATABASE_URL` y `connectionTimeout` de 5 s. Al probar contra Tiger: `baselineOnMigrate` en Flyway (el esquema `public` trae extensiones de serie), avisos de arranque más precisos y mensaje claro si el puerto está ocupado (el 8080 estaba ocupado en el equipo de Ivan) |
| 2026-11-28 | Ivan | Claude Code (Opus 5.5) en la app de escritorio, como revisor | Revisión del esqueleto antes de subirlo y ajuste de la búsqueda de secretos de `scripts/publicar.ps1`, que bloqueaba las contraseñas falsas de `ConfigTest.kt` | Comprobado que ningún valor real del `.env` está en los cambios; nueva regla: valores reales bloquean siempre, patrones en tests solo avisan | Pedido por Ivan: revisar que no se suba ninguna clave ni contraseña y subirlo automáticamente |
| 2026-11-28 | Ivan | Claude Code (Opus 5.5) en IntelliJ | Cambiar el puerto por defecto de 8080 a 8081 (el 8080 lo ocupa un servicio de Windows): `Config.kt`, `.env.example` (`PORT` y `VITE_API_URL`), `server/http-client.env.json` y `docs/` | Cambio en los tres archivos; en `docs/` no había menciones salvo la fila histórica de esta tabla, que se deja como está; el `.env` no se toca | El test `usaValoresPorDefectoParaLasOpcionales` de `ConfigTest.kt` esperaba 8080 y se actualizó a 8081 |
