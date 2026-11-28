# Arquitectura

## Visión general

```
Navegador (web/: Vite + TypeScript)
 ├─ Blockly ────────────► programa del alumno
 ├─ shared/Simulador ───► traza de ejecución (Kotlin compilado a JS)
 └─ Cocina (Three.js) ──► anima la traza paso a paso en 3D
          │
          │ POST /api/intentos  (programa + traza)
          ▼
Servidor Ktor
 ├─ shared/Simulador ───► vuelve a ejecutar y VALIDA (fuente de verdad)
 ├─ Tiger Data ─────────► guarda intento, errores, pistas
 └─ Gemini ─────────────► pista socrática / estudio del alumno
```

## Principio clave

**El simulador decide si el alumno acierta. Gemini nunca.**
El simulador es Kotlin determinista y está en `shared/`, así que el navegador y el servidor
ejecutan exactamente el mismo código. Gemini solo recibe el error ya detectado y lo explica.

## Cocina en 3D (Three.js)

- **Escena**: encimera, fogón, cazuela con medidor de 200 ml, vaso y robot.
- **Robot**: jerarquía de `Object3D` → `hombro` › `codo` › `muñeca` › `mano` (dos dedos).
  Cada instrucción se traduce en girar o mover una de esas piezas.
- **Objeto sujeto**: al cerrar la mano sobre el vaso, el vaso pasa a ser hijo de la mano
  (`mano.attach(vaso)`) y la sigue; al abrirla vuelve a la escena.
- **Agua**: cilindro cuya altura sigue los ml del estado; el chorro, unas partículas sencillas.
- **Fallos**: animaciones preparadas (vaso que cae y se rompe, charco en la mesa, cazuela que rebosa),
  lanzadas cuando la traza trae un error.
- **Del simulador a la animación**: la web recorre la traza; para cada paso interpola del
  "estado antes" al "estado después" y resalta el bloque correspondiente en Blockly.
- **Rendimiento**: formas simples y pocas luces, para que vaya bien en portátiles normales.

## Cómo llega el simulador a la web

1. `shared/` declara un objetivo `js { browser(); binaries.library() }` y marca con `@JsExport`
   la función de entrada (p. ej. `ejecutar(recetaJson, programaJson): String`).
2. Gradle genera un paquete JavaScript con sus tipos TypeScript (`.d.ts`).
3. `web/` lo importa como dependencia local en `package.json`.
4. Para la frontera Kotlin ↔ TypeScript se usa **JSON en texto**: es lo más simple y evita
   problemas con tipos de Kotlin que no existen en JavaScript.

## Simulador

- **Estado del mundo**: mano (posición, abierta, qué sujeta, inclinación), vaso (posición, ml),
  cazuela (ml), fuego, etc.
- **Instrucciones básicas**: `moverMano(destino)`, `abrirMano()`, `cerrarMano()`, `levantarMano()`,
  `bajarMano()`, `inclinarMano(grados)`, `enderezarMano()`, `esperar(segundos)`.
- **Precondiciones**: cada instrucción comprueba el estado antes de ejecutarse
  (p. ej. no se puede inclinar el vaso si no está encima de la cazuela).
- **Traza**: la ejecución devuelve una lista de pasos `{instrucción, estado antes, estado después, error?}`.
  Sirve para animar, para el botón de rebobinar y para que el profesor repita el intento.
- **Tipos de error**: `instruccion_desconocida`, `precondicion_no_cumplida`, `orden_incorrecto`,
  `paso_omitido`, `objetivo_no_cumplido`.

## Recetas (`levels/*.json`)

```json
{
  "id": "verter_200ml",
  "titulo": "Echa 200 ml de agua en la cazuela",
  "mundoInicial": { "vaso": { "ml": 250 }, "cazuela": { "ml": 0 } },
  "objetivo": { "cazuela.ml": 200, "vaso.posicion": "mesa", "mano.posicion": "reposo" },
  "instruccionesDisponibles": ["moverMano", "abrirMano", "cerrarMano", "..."],
  "conceptos": ["secuencia", "precondiciones"]
}
```

## Base de datos (Tiger Data)

```sql
usuarios(id uuid, nombre_usuario, nombre_visible, rol, hash_contrasena, auth0_sub, creado_en)  -- V2
teacher_instructions(student_id, text, created_at)
attempts(time, student_id, level_id, program jsonb, trace jsonb, success)   -- hypertable
mistakes(time, student_id, level_id, error_type, concept,
         ai_explanation, embedding vector(768))                             -- hypertable
hints(time, student_id, level_id, hint_level, text)                         -- hypertable
```

Las migraciones viven en `server/src/main/resources/db/migration` (Flyway).

**Nombres en español** para tablas y columnas (`usuarios`, `intentos`, `fallos`, `pistas`…).
Las tablas de arriba que aún están en inglés se renombrarán al crearlas. `usuarios` sustituye a
`students`: guarda alumnos y profesores (columna `rol`); la relación profesor–alumno llegará más adelante.

## Autenticación

- **Dos formas de entrar que conviven** (D14): usuario y contraseña (login de prueba, tokens JWT HS256
  firmados con `JWT_SECRET`) y, más adelante, **Auth0** (tokens RS256 validados con su JWKS).
- Cada proveedor de Ktor (`"local"`, `"auth0"`) traduce su token al mismo `UsuarioAutenticado(id, rol)`.
  Las rutas solo ven ese objeto: `conUsuario { … }` exige un token de cualquier proveedor y
  `soloProfesor { … }` además el rol profesor (403 si no).
- Un usuario de Auth0 se enlaza con su fila de `usuarios` por `auth0_sub`; uno local, por `hash_contrasena`.
- Código: `server/src/main/kotlin/cocina/server/auth/`. Contrato para la web: [`API.md`](API.md).

## Gemini

- **Pista**: recibe receta, paso fallido, tipo de error, nº de intentos, nivel de pista (1–3) e
  instrucciones del profesor. Devuelve JSON `{pista, concepto}`. Se filtra para que nunca contenga la solución.
- **Estudio del alumno**: recibe datos agregados de SQL (no eventos en bruto). Devuelve fortalezas,
  debilidades y recomendaciones.
- **Plan B**: si Gemini falla o no responde, se usan pistas predefinidas por tipo de error,
  para que la demo nunca se quede colgada.

## API (borrador)

Lo ya hecho, con el detalle de qué enviar y qué devuelve, está en [`API.md`](API.md).

| Método | Ruta | Para qué |
|---|---|---|
| POST | `/api/auth/login` | Inicio de sesión con usuario y contraseña ✅ |
| GET | `/api/auth/yo` | Datos del usuario del token ✅ |
| GET | `/api/recetas` | Lista de recetas |
| POST | `/api/intentos` | Guarda un intento y devuelve la validación |
| POST | `/api/pistas` | Pide una pista para el último error |
| GET | `/api/profesor/alumnos` | Lista con semáforo por concepto |
| GET | `/api/profesor/alumnos/{id}/intentos` | Línea de tiempo y trazas |
| POST | `/api/profesor/alumnos/{id}/estudio` | Estudio con IA |
| PUT | `/api/profesor/alumnos/{id}/instrucciones` | Instrucciones del profesor para la IA |
