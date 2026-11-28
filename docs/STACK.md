# Stack definitivo

Los marcados con 🟣 son de JetBrains (reto principal). Los marcados con ⭐ cubren un reto secundario.

## Lenguaje y proyecto

| Herramienta | Para qué |
|---|---|
| 🟣 **Kotlin** | Servidor y simulador |
| **TypeScript** | Frontend web |
| 🟣 **Kotlin Multiplatform** | Módulo `shared/` compilado para el servidor (JVM) y para la web (JavaScript, `@JsExport`) |
| 🟣 **Gradle (Kotlin DSL)** | Compilación de `server/` y `shared/` |
| **JDK 21** | Necesario para Gradle y el servidor |
| **Node.js LTS** | Necesario para Vite y la web |

## Frontend — `web/`

| Herramienta | Para qué |
|---|---|
| **Vite** + **TypeScript** | Proyecto web y servidor de desarrollo (`localhost:5173`) |
| **Three.js** | Cocina y robot en 3D: escena, cámara, luces, animación del brazo |
| Robot como jerarquía de `Object3D` | Hombro → codo → muñeca → mano: girar una pieza mueve las que cuelga |
| Formas simples de Three.js (`BoxGeometry`, `CylinderGeometry`…) | Robot, vaso, cazuela y fuego sin depender de modelos 3D externos |
| **GSAP** (o el bucle de animación de Three.js) | Interpolar cada movimiento del robot paso a paso |
| `OrbitControls` (addon de Three.js) | Girar la cámara alrededor de la cocina |
| **Blockly** | Editor de bloques del alumno |
| Simulador `shared` (compilado a JS) | Ejecutar el programa en el navegador para animarlo al instante |
| HTML + CSS | Paneles de receta, memoria, tutor y panel del profesor |
| 🟣 **WebStorm** / IntelliJ IDEA Ultimate | IDE para la parte web |

## Servidor — `server/`

| Herramienta | Para qué |
|---|---|
| 🟣 **Ktor Server** (Netty) | API REST, sirve también la web compilada (`web/dist`) |
| 🟣 **kotlinx.serialization** | JSON de la API |
| 🟣 **Exposed** | Acceso a la base de datos en Kotlin |
| **HikariCP** + driver **PostgreSQL JDBC** | Conexiones a Tiger Data |
| **Flyway** | Migraciones SQL versionadas en git (`server/src/main/resources/db/migration`) |
| ⭐ **Google GenAI SDK para Java** (`com.google.genai:google-genai`) | Llamadas a Gemini con salida JSON estructurada |
| **dotenv-kotlin** | Leer el `.env` en desarrollo |
| **Logback** | Logs |

## Simulador — `shared/`

| Herramienta | Para qué |
|---|---|
| 🟣 Kotlin puro (sin dependencias) | Estado del mundo, instrucciones, reglas y precondiciones |
| 🟣 **kotlin.test** | Tests del simulador (es la pieza que decide si el alumno acierta) |

## Datos e IA

| Herramienta | Para qué |
|---|---|
| ⭐ **Tiger Data** — servicio `cocina-de-programacion` | Postgres en la nube (plan gratuito, `us-east-1`) |
| ⭐ TimescaleDB **hypertables** + `time_bucket()` + continuous aggregates | Intentos, errores y pistas en el tiempo; estadísticas del profesor |
| ⭐ **pgvector / pgvectorscale** | Embeddings de errores → "alumnos con fallos parecidos" |
| ⭐ **Tiger CLI + MCP** | Gestionar la base de datos desde la terminal y desde el agente de IA |
| ⭐ **Tiger forks** | Copia de la base de datos para pruebas de cada desarrollador |
| ⭐ **Gemini** (`gemini-3.1-flash-lite`) | Tutor socrático, estudio del alumno, embeddings |

## Desarrollo y equipo

| Herramienta | Para qué |
|---|---|
| 🟣 **IntelliJ IDEA** | IDE para Kotlin (servidor y simulador); la Ultimate también sirve para la web |
| **Claude Code** dentro de IntelliJ | Agente de IA principal (compatible con Entire y con el MCP de Tiger) |
| 🟣 Junie / AI Assistant | Opcional; puede que Entire no grabe sus sesiones |
| ⭐ **Entire CLI** | Guarda cada sesión de IA junto a su commit |
| **Git + GitHub** (`Icayon/CocinaDeProgramacion`) | Repositorio, ramas y pull requests |
| **GitHub CLI (`gh`)** | Lo usa `scripts/publicar.ps1` para abrir los pull requests |

## Calidad y documentación

| Herramienta | Para qué |
|---|---|
| 🟣 **Qodana** | Análisis estático en cada pull request (GitHub Actions) |
| 🟣 **Kover** | Cobertura de tests del simulador |
| 🟣 **Dokka** | Documentación generada del código Kotlin |
| **GitHub Actions** | Compilar y pasar tests en cada pull request |

## Despliegue

| Herramienta | Para qué |
|---|---|
| Servidor privado del equipo | Demo siempre en marcha |
| **Docker** | Imagen única: Ktor sirviendo la API y la web compilada |
