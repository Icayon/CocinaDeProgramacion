# Arquitectura

## Visión general

```
Navegador (web/: Vite + TypeScript)
 ├─ Blockly ────────────► programa del alumno
 ├─ shared/Simulador ───► traza de ejecución (Kotlin compilado a JS)
 └─ Cocina (Three.js) ──► anima la traza paso a paso en 3D
          │
          │ POST /api/intentos  (recetaId + programa)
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
   la función de entrada `ejecutarJson(recetaJson, programaJson): String`.
   `nodejs()` está solo para pasar los tests de JS en Node; la web usa la versión de navegador
   (`./gradlew :shared:jsBrowserProductionLibraryDistribution` → `shared/build/dist/js/productionLibrary/`).
2. Gradle genera un paquete JavaScript con sus tipos TypeScript (`.d.ts`).
3. `web/` lo importa como dependencia local en `package.json`.
4. Para la frontera Kotlin ↔ TypeScript se usa **JSON en texto**: es lo más simple y evita
   problemas con tipos de Kotlin que no existen en JavaScript.

## Simulador (`shared/src/commonMain/kotlin/cocina/shared/`)

| Archivo | Contenido |
|---|---|
| `Mundo.kt` | Estado del mundo: `Mano`, `Vaso`, `Cazuela` |
| `Receta.kt` | `Receta` y `Objetivo` |
| `Programa.kt` | `Programa`, `Instruccion` y nombres de las instrucciones básicas |
| `Traza.kt` | `Traza`, `Paso`, `ErrorSimulacion` y `TipoError` |
| `Simulador.kt` | `ejecutar(receta, programa): Traza`, las reglas |
| `Exportado.kt` | `ejecutarJson(recetaJson, programaJson): String` (`@JsExport`) y la configuración JSON |

- **Estado del mundo**:
  - `mano`: `posicion` (reposo, vaso, cazuela, mesa), `abierta`, `sujeta` (nada, vaso), `levantada`, `inclinada`.
  - `vaso`: `posicion` (mesa, mano, suelo = roto), `ml`.
  - `cazuela`: `ml`.
- **Instrucciones básicas**: `moverMano(destino)`, `abrirMano`, `cerrarMano`, `levantarMano`,
  `bajarMano`, `inclinarMano`, `enderezarMano`, `esperar(segundos)`.
- **Reglas**:
  - `moverMano` sujetando el vaso sin haberlo levantado → `precondicion_no_cumplida` (lo arrastra).
  - `cerrarMano` necesita la mano abierta; si la mano está en el vaso, lo coge.
  - `inclinarMano` necesita sujetar el vaso.
  - `abrirMano` con el vaso levantado → el vaso cae al suelo y se rompe (`vaso_roto`);
    con el vaso bajado → lo deja en la mesa.
  - Después de cada paso: si el vaso tiene agua y está inclinado fuera de la cazuela → `vaso_derramado`
    (el vaso se queda con 0 ml).
  - `esperar(s)` con el vaso inclinado sobre la cazuela pasa `min(50·s, vaso.ml)` del vaso a la cazuela.
  - Una instrucción que no existe, que la receta no permite o con un argumento que falta o no vale
    → `instruccion_desconocida`.
- **Parada**: la ejecución se para en el **primer error**, sea del tipo que sea. Si el programa acaba sin
  errores, se compara el mundo final con el objetivo; si no se cumple → `objetivo_no_cumplido`.
- **Tipos de error**: `instruccion_desconocida`, `precondicion_no_cumplida`, `vaso_derramado`,
  `vaso_roto`, `objetivo_no_cumplido`. Cada uno lleva un mensaje corto en español para el alumno.
- **Sin hacer todavía**: la cazuela no rebosa; el fuego y otros objetos no existen.

## Formato JSON (frontera con la web)

La web llama a una sola función, `cocina.shared.ejecutarJson(recetaJson, programaJson)`, que devuelve
la traza como texto JSON. Nunca lanza excepciones: si el JSON no se entiende, devuelve una traza sin
pasos con un error `instruccion_desconocida`. Todos los valores de enumeraciones van en minúsculas y en español.
Los campos opcionales que no tienen valor no se escriben (no aparecen como `null`).

### Receta

Cada archivo `levels/<id>.json` tiene tres partes: `{ "receta": {…}, "programaInicial": {…}, "solucion": {…} }`.
`programaInicial` es el programa con el que empieza el alumno (con un error a propósito) y `solucion`
el correcto, que **nunca se envía a la web**. Un test del servidor comprueba que en cada receta la
solución cumple el objetivo y el programa inicial falla. La receta tiene esta forma:

```json
{
  "id": "verter_200ml",
  "titulo": "Echa 200 ml de agua en la cazuela",
  "mundoInicial": {
    "mano": { "posicion": "reposo", "abierta": true, "sujeta": "nada", "levantada": false, "inclinada": false },
    "vaso": { "posicion": "mesa", "ml": 250 },
    "cazuela": { "ml": 0 }
  },
  "objetivo": { "cazuelaMl": 200, "vasoPosicion": "mesa", "manoPosicion": "reposo" },
  "instruccionesDisponibles": ["moverMano", "abrirMano", "cerrarMano", "levantarMano",
                               "bajarMano", "inclinarMano", "enderezarMano", "esperar"],
  "conceptos": ["secuencia", "precondiciones"]
}
```

- `mundoInicial`: cualquier campo que falte toma el valor de arriba (mano en reposo, abierta, vacía,
  bajada y derecha; vaso en la mesa con 250 ml; cazuela vacía). Basta con `{ "vaso": { "ml": 250 } }`.
- `objetivo`: los tres campos son opcionales; solo se comprueban los que estén.
- `instruccionesDisponibles`: si falta, se permiten todas las básicas.
- Los campos desconocidos (como `conceptos`) se ignoran.

### Programa

```json
{ "instrucciones": [
  { "nombre": "moverMano", "destino": "vaso" },
  { "nombre": "cerrarMano" },
  { "nombre": "levantarMano" },
  { "nombre": "moverMano", "destino": "cazuela" },
  { "nombre": "inclinarMano" },
  { "nombre": "esperar", "segundos": 4 },
  { "nombre": "enderezarMano" },
  { "nombre": "moverMano", "destino": "mesa" },
  { "nombre": "bajarMano" },
  { "nombre": "abrirMano" },
  { "nombre": "moverMano", "destino": "reposo" }
] }
```

Este es el programa correcto de `verter_200ml`. `destino` solo lo usa `moverMano` (reposo, vaso,
cazuela, mesa) y `segundos` (entero mayor que 0) solo lo usa `esperar`.

### Traza

```json
{
  "recetaId": "verter_200ml",
  "pasos": [
    {
      "indice": 0,
      "instruccion": { "nombre": "moverMano", "destino": "vaso" },
      "antes":   { "mano": { "posicion": "reposo", "abierta": true, "sujeta": "nada", "levantada": false, "inclinada": false },
                   "vaso": { "posicion": "mesa", "ml": 250 }, "cazuela": { "ml": 0 } },
      "despues": { "mano": { "posicion": "vaso", "abierta": true, "sujeta": "nada", "levantada": false, "inclinada": false },
                   "vaso": { "posicion": "mesa", "ml": 250 }, "cazuela": { "ml": 0 } }
    }
  ],
  "mundoFinal": { "mano": { "...": "..." }, "vaso": { "...": "..." }, "cazuela": { "ml": 200 } },
  "objetivoCumplido": true
}
```

- `pasos`: uno por instrucción ejecutada. Si hay un error, el paso que falla es el último y lleva
  `"error"`; las instrucciones siguientes no aparecen.
- `despues` del paso que falla: en `precondicion_no_cumplida` e `instruccion_desconocida` es igual a
  `antes`; en `vaso_roto` el vaso está en `"suelo"` con 0 ml; en `vaso_derramado` el vaso tiene 0 ml.
- `error` (en el paso y en la traza):
  `{ "tipo": "vaso_roto", "mensaje": "Has abierto la mano con el vaso levantado: el vaso se ha caído y se ha roto.", "paso": 4 }`.
  En `objetivo_no_cumplido` no hay `paso` y solo aparece en la traza.
- `objetivoCumplido`: `true` solo si no hay ningún error.

## Base de datos (Tiger Data)

```sql
usuarios(id uuid, nombre_usuario, nombre_visible, rol, hash_contrasena, auth0_sub, creado_en)  -- V2
instrucciones_profesor(id, alumno_id, profesor_id, texto, creado_en)                 -- V4 (vale la más reciente)
intentos(id, alumno_id, receta_id, programa jsonb, traza jsonb, exito, creado_en)   -- V3, hypertable
fallos(intento_id, alumno_id, receta_id, tipo_error, paso, mensaje, concepto,
       creado_en)                                                         -- V3, hypertable
pistas(id, alumno_id, receta_id, intento_id, nivel, texto, concepto, origen, creado_en) -- V4, hypertable
estudios(id, alumno_id, profesor_id, origen, resumen, dificultades, fortalezas, recomendaciones,
         datos jsonb, creado_en)                                         -- V5
```

Las migraciones viven en `server/src/main/resources/db/migration` (Flyway).

- `intentos` y `fallos` son hypertables de TimescaleDB sobre `creado_en`; su clave primaria incluye
  `creado_en` (`(id, creado_en)` y `(intento_id, creado_en)`). Un intento fallido tiene un fallo, guardado
  en la misma transacción y con el mismo `creado_en`. `fallos` no tiene clave foránea a `intentos`
  (TimescaleDB no las admite bien entre hypertables).
- `receta_id` es el id de `levels/<id>.json`: las recetas viven en archivos, no en la base de datos.
- `concepto` del fallo: `precondicion_no_cumplida` y `vaso_roto` → precondiciones; `vaso_derramado`,
  `objetivo_no_cumplido` e `instruccion_desconocida` → secuencia (solo si la receta tiene ese concepto).
  En una receta con el concepto `medir` (p. ej. `medir_200ml`), `objetivo_no_cumplido` → medir.
- **Datos de demo** (`server/.../demo/`): con `LOGIN_PRUEBA_ACTIVO=true` y `DATOS_DEMO=true` el servidor carga al
  arrancar intentos, fallos y pistas de ejemplo de ana, luis y sara si no están (ids fijos: es idempotente).
  `./gradlew :server:recargarDemo` borra `pistas`, `fallos`, `intentos`, `estudios` e `instrucciones_profesor`
  (nunca `usuarios`) y la vuelve a cargar. Guion en [`DEMO.md`](DEMO.md).
- `pistas.origen`: `gemini` o `predefinida`; `pistas.intento_id` es el intento fallido sobre el que se dio.
- `instrucciones_profesor`: en la fase 3 solo se leen; el endpoint para escribirlas llega después.
- Más adelante: `ai_explanation` y `embedding vector(768)` en `fallos`.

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

- **Pista** (`server/.../tutor/`, hecho en la fase 3): SDK oficial `com.google.genai:google-genai`
  detrás de la interfaz `ClienteGemini` (los tests usan uno falso), con `GEMINI_API_KEY` y `GEMINI_MODEL`.
  - Recibe título y objetivo de la receta, el programa del alumno numerado desde 1, el tipo, el paso y el
    mensaje del error, el nivel de pista y las instrucciones del profesor para ese alumno si las hay.
  - Nivel según los fallos del alumno en la receta: 1–2 → 1 (pregunta general), 3–4 → 2 (sobre el tipo
    de error), 5 o más → 3 (qué paso revisar, como mucho una instrucción nombrada).
  - Responde JSON `{pista, concepto}` con un `responseSchema`. Si el concepto no es de la receta, se usa
    el del tipo de error.
  - **Nunca la solución**: la instrucción de sistema lo prohíbe y, además, el servidor descarta la pista
    si nombra 3 o más instrucciones (por su nombre o por el verbo: «inclina», «levántalo»…), si está
    vacía o si pasa de 400 caracteres (`tutor/Filtro.kt`).
  - Tiempo máximo: 10 s (en el SDK y con `withTimeoutOrNull` en el servidor).
- **Estudio del alumno** (`server/.../profesor/`, hecho en la fase 4): recibe solo datos **agregados**
  (`AgregadosAlumno`: intentos y fallos por receta, por tipo de error, por paso y por concepto, las pistas por
  nivel y la instrucción del profesor), nunca trazas, programas ni el nombre del alumno. Devuelve JSON
  `{resumen, dificultades, fortalezas, recomendaciones}`; las recomendaciones son opciones para el profesor,
  no órdenes. Se guarda en `estudios` con los datos usados. Si Gemini falla, tarda o responde algo que no
  vale, se calcula un estudio con plantillas solo a partir de los datos (`origen: "datos"`).
  - Los agregados se calculan en Kotlin (`profesor/Agregados.kt`) a partir de lecturas sencillas: basta
    para la demo; con muchos alumnos habría que agregar en SQL (TimescaleDB).
- **Resumen de la clase**: sin IA. Por receta, alumnos que la intentan y la resuelven, y los fallos
  (tipo y paso) que tienen más alumnos distintos.
- **Plan B**: si Gemini falla, no responde a tiempo o su pista se descarta, se usa una pista predefinida
  por tipo de error y nivel (`tutor/Predefinidas.kt`, 15 textos), para que la demo nunca se quede colgada.

## API (borrador)

Lo ya hecho, con el detalle de qué enviar y qué devuelve, está en [`API.md`](API.md).

| Método | Ruta | Para qué |
|---|---|---|
| POST | `/api/auth/login` | Inicio de sesión con usuario y contraseña ✅ |
| GET | `/api/auth/yo` | Datos del usuario del token ✅ |
| GET | `/api/recetas` | Lista de recetas ✅ |
| GET | `/api/recetas/{id}` | Receta y programa inicial (sin solución) ✅ |
| POST | `/api/intentos` | Guarda un intento y devuelve la validación ✅ |
| POST | `/api/pistas` | Pide una pista para el último error ✅ |
| GET | `/api/profesor/alumnos` | Lista de alumnos con intentos, fallos y recetas resueltas ✅ |
| GET | `/api/profesor/alumnos/{id}` | Detalle: intentos con traza, fallos, pistas y estudios ✅ |
| PUT | `/api/profesor/alumnos/{id}/instrucciones` | Instrucción del profesor para la IA ✅ |
| POST | `/api/profesor/alumnos/{id}/estudio` | Estudio con IA (o calculado con los datos) ✅ |
| GET | `/api/profesor/clase` | Resumen de la clase sin IA: fallos más repetidos ✅ |
