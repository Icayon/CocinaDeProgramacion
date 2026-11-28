# Changelog

Registro de todos los cambios del proyecto, del más reciente al más antiguo.
Formato: fecha · autor · qué cambió y por qué.

## 2026-11-28 (tarde)

### Cambiado
- Frontend: de Compose Multiplatform a **Vite + TypeScript + Three.js** con Blockly (decisión D11).
  El servidor Ktor y el simulador en `shared/` siguen en Kotlin; `shared` se compilará también a JavaScript.
- `docs/STACK.md`, `docs/ARQUITECTURA.md` (nuevas secciones "Cocina en 3D" y "Cómo llega el simulador a la web"),
  `README.md` y `docs/FLUJO_DE_TRABAJO.md` actualizados; la carpeta del frontend pasa a ser `web/`.
- `.gitignore`: bloque para Node/Vite (`node_modules/`, `dist/`, `.vite/`, `*.tsbuildinfo`).
- `.env.example` y `.env`: `CLIENT_URL` pasa a `http://localhost:5173` (Vite) y vuelve `VITE_API_URL`
  (solo direcciones públicas).

### Añadido
- `docs/PARA_COMPANEROS.md`: guía de puesta en marcha para el resto del equipo, con resolución de problemas
  y un prompt para su agente de IA.

### Repositorio
- Primer push de la plantilla y la documentación a `Icayon/CocinaDeProgramacion`, encima del historial
  existente. Se conserva la configuración de Entire ya subida (`.entire/`, `.claude/settings.json`,
  `.agents/hooks.json`, con Claude Code y Antigravity) y se borra `client/.gitkeep` (el frontend vive en `web/`).
- `scripts/publicar.ps1`: la búsqueda de secretos ignora el propio script y los ejemplos de documentación
  con contraseñas de mentira (`CONTRASEÑA`, `password`, `xxxx`), sin dejar de detectar las reales.

## 2026-11-28

### Añadido
- Estructura inicial del repositorio: `shared/`, `server/`, `levels/` (`composeApp/` lo generará el asistente KMP).
- `.gitignore` para Kotlin, Gradle, IntelliJ y secretos (`.env`, `.entire/settings.local.json`).
- `.env.example`: plantilla con `GEMINI_API_KEY`, `DATABASE_URL`, `GEMINI_MODEL`, `PORT`, `CLIENT_URL`, `APP_ENV`.
- Documentación: `README.md`, `docs/STACK.md`, `docs/ARQUITECTURA.md`, `docs/DECISIONES.md`, `docs/FLUJO_DE_TRABAJO.md`.
- `scripts/publicar.ps1`: sube cambios con comprobación de secretos, commit, push y pull request.
  Probado contra un remoto local: bloquea en `main`, sin CHANGELOG, con claves del `.env` o con patrones
  de claves (`AIza…`, cadenas `postgres://usuario:contraseña@`), y sube correctamente cuando todo está bien.
- `.gitattributes`: saltos de línea LF para todo el equipo (CRLF solo en scripts de Windows).

### Infraestructura
- Servicio de Tiger Cloud `cocina-de-programacion` (plan gratuito, `us-east-1`, TimescaleDB 2.32.1;
  pgvector y pgvectorscale disponibles sin activar).
- MCP de Tiger instalado para Claude Code.

### Cambiado
- Stack: de PERN (TypeScript) a todo Kotlin (Compose Multiplatform web + Ktor + shared). Ver D5 en `docs/DECISIONES.md`.
- `.gitignore` y `.env.example` adaptados de Node/Vite a Kotlin/Gradle; se elimina la variable `VITE_API_URL` y la carpeta `client/`.
