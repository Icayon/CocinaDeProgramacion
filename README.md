# 🍳 CocinaDeProgramacion

Aprende a programar enseñando a un **robot cocinero** a seguir recetas.

El robot hace **exactamente** lo que le dices, ni más ni menos. No entiende "vierte 200 ml de agua":
hay que explicarle cada movimiento (mover la mano al vaso, abrirla, cerrarla, levantarla, llevarla
a la cazuela, inclinarla…). Así se aprende cómo piensa un ordenador antes de escribir una sola línea de código.

## Qué hace

- **Alumno**: escribe instrucciones con bloques, ve al robot ejecutarlas paso a paso y ve sus fallos
  (agua derramada, vaso roto…). Un tutor con **Gemini** le da pistas con preguntas, nunca la solución.
- **Profesor**: ve el progreso y los fallos de cada alumno (y su porqué), repite sus intentos,
  pide a la IA un estudio del alumno y le da instrucciones sobre cómo enseñarle.

## Tecnología

Frontend en **TypeScript + Three.js** (cocina en 3D) y **Blockly**; servidor en **Kotlin + Ktor**;
simulador en un módulo **Kotlin Multiplatform** que usan a la vez la web y el servidor.
Datos en **Tiger Data** (Postgres + TimescaleDB), tutor con **Gemini API** y **Entire** para el historial de sesiones de IA.
Detalle completo en [docs/STACK.md](docs/STACK.md).

## Estructura

```
web/          Frontend Vite + TypeScript + Three.js: cocina 3D, robot, Blockly, panel del profesor
server/       Ktor: API, Gemini, Tiger Data
shared/       Kotlin Multiplatform: tipos, simulador y recetas (lo usan frontend y servidor)
levels/       Recetas en JSON (las tres misiones de pinche de la tortilla)
prototipos/   Prototipos del frontend sin compilar (hoy: prototipos/cocina-palabras, «Cooking Code»)
docs/         Documentación del proyecto
scripts/      Automatizaciones (subir a GitHub, etc.)
```

## Estado actual

| Parte | Estado |
|---|---|
| Simulador (vaso y tortilla), 3 misiones de pinche, intentos, pistas con Gemini, panel básico del profesor | ✅ `shared/`, `server/`, `levels/` |
| Prototipo del frontend: intro, login temporal, zona de alumnos, sala del profesorado y juego | ✅ `prototipos/cocina-palabras/` (sin servidor: guarda en el navegador) |
| `web/` (Vite + TypeScript + Three.js + Blockly) | ❌ Por crear |
| Auth0 y conexión del frontend con el servidor | ❌ Pendiente |
| **Sistema de profesores** (clases, relación profesor–alumno, notas, niveles adaptados) | ⚠️ **No implementado**: solo hay la interfaz con datos de ejemplo y un panel básico en el servidor |

Para unir el frontend con el backend, empieza por [docs/FRONTEND.md](docs/FRONTEND.md).

## Empezar

1. Sigue [docs/FLUJO_DE_TRABAJO.md](docs/FLUJO_DE_TRABAJO.md) para instalar todo y configurar Entire.
2. Copia la plantilla de variables y pega tus claves: `Copy-Item .env.example .env`
3. Para subir cambios: `./scripts/publicar.ps1 -Mensaje "Qué has hecho"`

## Documentación

| Documento | Contenido |
|---|---|
| [docs/STACK.md](docs/STACK.md) | Todo lo que se usa y para qué |
| [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) | Cómo encajan las piezas, simulador, base de datos |
| [docs/DECISIONES.md](docs/DECISIONES.md) | Por qué se eligió cada cosa |
| [docs/FLUJO_DE_TRABAJO.md](docs/FLUJO_DE_TRABAJO.md) | Instalación, ramas, commits, Entire, seguridad |
| [docs/PARA_COMPANEROS.md](docs/PARA_COMPANEROS.md) | Puesta en marcha paso a paso para cada miembro del equipo |
| [docs/FRONTEND.md](docs/FRONTEND.md) | **Guía de integración del frontend**: pantallas, datos, contratos y dónde va cada cosa |
| [docs/API.md](docs/API.md) | Contrato de la API: endpoints, qué enviar, qué devuelve y cómo mandar el token |
| [docs/USUARIOS_PRUEBA.md](docs/USUARIOS_PRUEBA.md) | Usuarios y contraseñas para probar el inicio de sesión |
| [docs/DEMO.md](docs/DEMO.md) | Guion de la demo y cómo preparar los datos antes de presentar |
| [docs/AGENTES.md](docs/AGENTES.md) | Tareas hechas con agentes de IA: qué se aceptó y qué se cambió |
| [CHANGELOG.md](CHANGELOG.md) | Registro de todos los cambios |
