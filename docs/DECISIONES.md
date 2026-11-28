# Registro de decisiones

Cada decisión importante, con su motivo. Las nuevas van al final.

---

### D1 · El simulador decide, Gemini solo explica — 2026-11-28
**Motivo:** si la IA juzga los programas puede equivocarse o dar la solución sin querer.
Un simulador determinista es fiable y comprobable con tests.

### D2 · Metáfora de la receta de cocina con un robot literal — 2026-11-28
**Motivo:** una receta ya es un algoritmo. Los fallos visibles (agua derramada, vaso roto)
se recuerdan mejor que un mensaje de error.

### D3 · Progresión: instrucciones básicas → bucles → funciones propias — 2026-11-28
**Motivo:** el alumno descubre los bucles al necesitar medir 200 ml y las funciones al cansarse
de repetir pasos; al final crea su propio `verter(ml)`.

### D4 · Postgres (Tiger Data) en vez de MongoDB — 2026-11-28
**Motivo:** reto secundario de Tiger Data, y los datos son eventos en el tiempo
(hypertables) con búsqueda de errores parecidos (pgvector).

### D5 · Todo en Kotlin: Compose Multiplatform web + Ktor + módulo shared — 2026-11-28
**Alternativas:** PERN en TypeScript; React + Ktor.
**Motivo:** máximo encaje con el reto de JetBrains y el simulador se escribe una sola vez
y lo usan navegador y servidor.
**Coste asumido:** no hay Blockly; el editor de bloques se hace a mano.
**Estado:** el frontend Compose queda sustituido por D11. Ktor y el módulo `shared` se mantienen.

### D6 · Claude Code dentro de IntelliJ como agente principal — 2026-11-28
**Motivo:** Entire graba sus sesiones y ya tiene el MCP de Tiger. Junie no aparece en la lista
de agentes soportados por Entire (pendiente de comprobar).

### D7 · Servicio Tiger en plan gratuito, región us-east-1 — 2026-11-28
**Motivo:** coste cero. El plan gratuito solo permite `us-east-1` (se intentó `eu-central-1`).

### D8 · Desarrollo en local; servidor privado solo para la demo — 2026-11-28
**Motivo:** menos puntos de fallo y desarrollo más fluido; la demo queda siempre accesible.

### D9 · Secretos solo en `.env`, nunca en prompts — 2026-11-28
**Motivo:** Entire sube las transcripciones de la IA al repositorio.

### D10 · Script `scripts/publicar.ps1` para subir cambios — 2026-11-28
**Motivo:** que los tres suban igual: rama propia, comprobación de secretos, commit, push y pull request.

### D11 · Frontend en TypeScript + Three.js (cocina en 3D) — 2026-11-28
**Decisión del equipo.** Sustituye al frontend Compose de D5.
**Cómo encaja con Kotlin:** el servidor sigue en Ktor y el simulador sigue en `shared/` (Kotlin
Multiplatform). `shared` se compila también a JavaScript con `@JsExport`, y la web lo importa como
un paquete más: el simulador sigue escrito una sola vez.
**Ventajas:** cocina y robot en 3D; el brazo del robot es una jerarquía natural de `Object3D`
(hombro → codo → muñeca → mano); vuelve a estar disponible Blockly para el editor.
**Coste asumido:** dos lenguajes (Kotlin y TypeScript); menos peso de JetBrains en el frontend
(se compensa con WebStorm/IntelliJ, Ktor, Exposed, KMP, Qodana y Kover); el 3D lleva más trabajo
que el 2D, así que el robot se construye con formas simples (cajas, cilindros) en lugar de modelos complejos.

### D12 · Entire solo graba las sesiones de agentes en JetBrains Air — 2026-11-28
**Decisión de Ivan.** Las sesiones de la app de escritorio de Claude (usada para revisar y preparar
prompts) no se graban; las de Claude lanzado desde Air, sí.
**Cómo:** los hooks de Entire en `.claude/settings.json` salen sin hacer nada si
`CLAUDE_CODE_ENTRYPOINT` vale `claude-desktop`. Air lanza el `claude` de la terminal, que no tiene ese valor.
**Requisito:** que `sh` (Git para Windows, `C:\Program Files\Git\bin`) esté en el PATH, porque los hooks lo usan.
**Coste asumido:** `entire status` no lista Claude Code (busca el texto original de los hooks).
Si alguien ejecuta `entire enable` y marca Claude Code, Entire volvería a añadir los hooks sin el filtro:
hay que no marcarlo (los hooks ya están en el repositorio).

### D13 · Entire tapa los correos electrónicos de las sesiones — 2026-11-28
**Decisión de Ivan.** Las transcripciones de Claude incluyen el correo de la cuenta de quien la usa,
y se suben al repositorio con cada checkpoint.
**Cómo:** regla de redacción de Entire en `.entire/settings.json` que sustituye cualquier correo por
`REDACTED`. Es genérica para no publicar el correo de nadie en la propia regla.
**Límite:** la redacción de Entire es "best effort"; las claves siguen fuera de los prompts (D9).
