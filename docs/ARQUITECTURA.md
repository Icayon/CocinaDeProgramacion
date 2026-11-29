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

Hay **dos mundos**. La receta dice cuál con el campo `mundo`: `"tortilla"` o, si falta, el del vaso.

| Archivo | Contenido |
|---|---|
| `Mundo.kt` | Estado del mundo del vaso: `Mano`, `Vaso`, `Cazuela` |
| `Receta.kt` | `Receta` y `Objetivo` (vaso) |
| `Cocina.kt` | Estado del mundo tortilla: `Cocina`, `Cocinero`, objetos, `Sarten`, `Charco` y `Tiempos` |
| `RecetaTortilla.kt` | `RecetaTortilla` y `ObjetivoTortilla` (con `estructurasObligatorias`) |
| `Programa.kt` | `Programa`, `Instruccion` (también los bloques con estructura) y las instrucciones del vaso |
| `Bloques.kt` | Nombres de acciones, estructuras y condiciones de la tortilla, `Limites`, `contarBloques()` y `rutaComoTexto()` |
| `Traza.kt` | `TrazaDe<M>`, `PasoDe<M>` (alias `Traza`/`Paso` para el vaso y `TrazaTortilla`/`PasoTortilla`), `ErrorSimulacion` y `TipoError` |
| `Simulador.kt` | `ejecutar(receta, programa): Traza`, las reglas del vaso |
| `SimuladorTortilla.kt` | `ejecutarTortilla(receta, programa): TrazaTortilla`, las reglas del cocinero literal |
| `Exportado.kt` | `ejecutarJson(recetaJson, programaJson): String` (`@JsExport`), `simular(recetaJson, programa)` para el servidor y la configuración JSON |

### Mundo del vaso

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
- **Sin hacer todavía**: la cazuela no rebosa. El vaso no admite bloques con estructura (`repetir`… son
  `instruccion_desconocida`).

### Mundo de la tortilla

La cocina del prototipo `cocina-palabras` (ya integrado en `web/`; el original sigue en el historial de git). En `levels/` están las tres misiones de pinche (secuencia). Los nombres son
**los mismos que en su `acciones.json`**, para que la web anime la cocina 3D sin traducir nada.

- **Estado** (`Cocina`, todos los campos con valor por defecto, como en el prototipo al empezar):
  - `cocinero`: `lugar` (`nevera`, `despensa`, `encimera`, `fogon`, `armario`, `mesa`; si falta, en medio de la
    cocina) y `manos` (lo que lleva: `patatas`, `huevos`, `aceite`, `cuenco`, `plato`, `plato2`).
  - `patatas` (`posicion`, `cortadas`), `huevos` (`posicion`), `cuenco` (`posicion`, `batido`), `aceite`
    (`posicion`), `plato` y `plato2` (`posicion`, `racion`). `posicion` es un lugar, `manos`, `suelo`, `sarten`
    o `usado` (los huevos ya batidos). Al empezar: patatas y aceite en la despensa, huevos en la nevera, cuenco en
    la encimera y los dos platos en el armario (el fregadero).
  - `neveraAbierta`, `fuegoEncendido`, `racionesServidas`, `charcos` (`[{tipo: aceite|huevo, lugar}]`) y `tic`.
  - `sarten`: `aceite`, `patatas`, `coccionPatatas`, `huevo`, `cuajado`, `volteada`, `coccionVuelta`,
    `racionesSacadas` y, para animar el fallo, `rota` y `quemada`.
- **Tiempo en tics**: cada acción dura 1 tic; `esperar(s)` dura s tics (3 si no se dice) y `remover` fríe 1 tic
  más. Con el fuego encendido: las patatas se doran a los **6** tics y se queman a los **12**; la tortilla cuaja a
  los **4** (antes, darle la vuelta la rompe) y está lista por el otro lado a los **3**; si pasa **8** tics de más
  al fuego, se quema. Con el fuego apagado no se cocina nada.
- **Condiciones**: `manos_vacias`, `patatas_doradas`, `tortilla_cuajada`, `tortilla_lista`, `fuego_encendido`,
  `fuego_apagado` y `tengo_objeto` (con `objeto`).
- **Reglas del cocinero literal**: cada acción ocurre donde está el cocinero; no camina solo a ningún sitio.
  Hacer algo que ya está hecho (abrir la nevera abierta, cortar patatas cortadas) es `precondicion_no_cumplida`;
  coger lo que ya se lleva no es un error. La ejecución se para en el primer error, como en el vaso.

| Acción | Parámetros | Qué hace (y cuándo falla) | Qué anima la web |
|---|---|---|---|
| `ir_a` | `lugar` | Va al mueble. | El cocinero camina hasta el mueble |
| `coger` | `objeto` (opcional: lo único que haya allí) | Lo coge si está junto a él (lo de la nevera, solo abierta). Manos llenas → `manos_ocupadas`; no está → `objeto_no_disponible` («Aquí no hay huevos.»). El cuenco solo se coge batido. | Alarga los brazos; el objeto pasa a la mano |
| `dejar` | `lugar` (opcional: el de delante) | Lo deja en el mueble. En la mesa, un plato con ración se sirve. Otro lugar → `lugar_equivocado`. | Brazos al mueble; el objeto se queda en él |
| `cortar` | — | En la encimera, con las patatas en la mano o en la tabla: quedan cortadas en la tabla. | Cuchillo arriba y abajo; patatas en rodajas |
| `batir` | — | En la encimera, con el cuenco y los huevos: cuenco batido, huevos `usado`. | Batidor girando; cuenco amarillo |
| `encender_fuego` / `apagar_fuego` | — | Solo en el fogón. | Llama del fogón que aparece o se apaga |
| `echar` | `objeto` (opcional: lo que lleva) | En el fogón: aceite (sartén con aceite), patatas (cortadas y con aceite) o huevo batido (con las patatas doradas). **Fuera del fogón cae al suelo** → `lugar_equivocado`: charco de aceite o de huevo en ese sitio, o patatas en el suelo. | Inclina el objeto; chorro a la sartén, o charco / patatas en el suelo |
| `remover` | — | En el fogón, con patatas sin huevo: fríe 1 tic más. | Mueve la espátula en la sartén |
| `esperar` | `segundos` (1–15, por defecto 3) | Pasan los tics. | El reloj corre; la comida cambia de color |
| `dar_la_vuelta` | — | En el fogón, con un plato vacío en la mano. Sin cuajar → `tortilla_rota` (`sarten.rota`). | La tortilla salta y gira; si `rota`, se rompe al caer |
| `emplatar` | — | En el fogón, con un plato vacío y la tortilla lista: media tortilla al plato. Con la segunda, la sartén se vacía. | Media tortilla pasa al plato |
| `servir` | — | En la mesa, con un plato con ración y el fuego apagado: `racionesServidas` + 1. | Deja el plato en la mesa |
| `abrir` / `cerrar` | — | Solo junto a la nevera. | Puerta de la nevera |
| `limpiar` | — | Quita los charcos de ese sitio. | Fregona; el charco desaparece |

Si un paso acaba en `comida_quemada`, `despues.sarten.quemada` es `true` (la web oscurece la comida). Si en
`despues` hay un charco nuevo o las patatas están en `suelo`, la web anima la caída.
- **Errores nuevos**: `lugar_equivocado`, `manos_ocupadas`, `objeto_no_disponible`, `comida_quemada`,
  `tortilla_rota` y `bucle_sin_fin`. Los del vaso se mantienen y la tortilla también usa
  `instruccion_desconocida`, `precondicion_no_cumplida` y `objetivo_no_cumplido`.
- **Estructuras** (`estructuras` de `acciones.json`), con límites para que nada se cuelgue:
  - `repetir` (`veces` de 1 a 10, `cuerpo`); fuera de eso, `instruccion_desconocida`.
  - `repetir_hasta` (`condicion`, `negada`, `cuerpo`): comprueba la condición antes de cada vuelta y para
    cuando se cumple. Con el cuerpo vacío espera 1 tic por vuelta. Tras 20 vueltas sin cumplirse → `bucle_sin_fin`.
  - `si` (`condicion`, `negada`, `cuerpo`): si no se cumple, se salta el cuerpo.
  - `aprender` (`receta`, `cuerpo`): guarda una receta (una función); no ejecuta nada.
  - `usar_receta` (`receta`): ejecuta una receta guardada antes. Sin guardar → `instruccion_desconocida`; si se
    usa a sí misma (directa o indirectamente) o hay más de 5 recetas anidadas → `bucle_sin_fin`.
  - Una traza tiene como mucho **500 pasos**: el paso 501 lleva `bucle_sin_fin`.
- **Objetivo** (`ObjetivoTortilla`, todo opcional): `patatasCortadas`, `huevosBatidos`, `neveraCerrada`,
  `fuegoEncendido` (`true` encendido, `false` apagado), `aceiteEnSarten`, `patatasDoradas`, `tortillaVolteada`,
  `tortillaLista`, `racionesServidas`, `sinCharcos` y **`estructurasObligatorias`**: estructuras que el programa
  tiene que **ejecutar**. Cada elemento es un grupo de alternativas: `["aprender", "usar_receta"]` pide las dos;
  `[["si", "repetir_hasta"]]`, una de las dos. Si todo lo demás se cumple pero falta alguna →
  `objetivo_no_cumplido` con `estructurasQueFaltan` y un mensaje como «La receta sale bien, pero esta misión es
  para practicar los bucles: usa «repetir hasta».». Si falla otra parte del objetivo, se dice eso primero.

| Misión (`levels/`) | Objetivo | Error típico | Error | Solución (bloques) |
|---|---|---|---|---|
| `pinche_1_patata` | `patatasCortadas`, `manosVacias` | corta con la patata en la mano / sin el cuchillo | `precondicion_no_cumplida` / `objeto_no_disponible` | despensa, coger, encimera, dejar, coger cuchillo, cortar, dejar (7) |
| `pinche_2_huevos` | `huevosBatidos` | bate con los huevos en la mano / coge con la nevera cerrada | `precondicion_no_cumplida` / `objeto_no_disponible` | nevera, abrir, coger, cerrar, encimera, dejar, batir (7) |
| `pinche_3_cocinar` | `tortillaLista`, `salEnTortilla`, `fuegoEncendido: false` | echa el huevo con las patatas sin dorar / sin sal | `precondicion_no_cumplida` / `objetivo_no_cumplido` | sal al bol, aceite, fuego, patatas, esperar, huevo, plato, vuelta, esperar, apagar (27) |

Las tres empiezan con el programa vacío y la cocina como la deja la anterior, y llevan `rango` («pinche»), título,
`concepto`, `subobjetivos` y los textos del chef (`chef.explicacion`, `chef.analogia`, `chef.fin`). Las
estructuras (`repetir`, `si`, `aprender`…) siguen en el simulador, pero ninguna misión actual las usa.

## Formato JSON (frontera con la web)

La web llama a una sola función, `cocina.shared.ejecutarJson(recetaJson, programaJson)`, que devuelve
la traza como texto JSON. Nunca lanza excepciones: si el JSON no se entiende, devuelve una traza sin
pasos con un error `instruccion_desconocida`. Todos los valores de enumeraciones van en minúsculas y en español.
Los campos opcionales que no tienen valor no se escriben (no aparecen como `null`).

### Receta

Cada archivo `levels/<id>.json` tiene tres partes: `{ "receta": {…}, "programaInicial": {…}, "solucion": {…} }`.
`programaInicial` es el programa con el que empieza el alumno (en las misiones de pinche, vacío) y `solucion`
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
- Una receta de la tortilla lleva `"mundo": "tortilla"`; su `mundoInicial` es una `Cocina`, su `objetivo` un
  `ObjetivoTortilla` y `instruccionesDisponibles` incluye las estructuras que se pueden usar (por defecto,
  todas las acciones y estructuras). Ejemplo completo: `levels/pinche_3_cocinar.json`.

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

Este es el programa correcto de una receta del vaso (la antigua `verter_200ml`; en `levels/` ya no hay
ninguna, pero el formato y el simulador del vaso siguen). `destino` solo lo usa `moverMano` (reposo, vaso,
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
- `ruta` (en cada paso y en el error): dónde está el bloque en el programa. En el vaso es `[indice]`.

### Bloques con estructura (mundo tortilla)

Un bloque es siempre `{ "nombre": …, …campos }` y solo lleva los campos que usa. Los bloques con estructura
llevan los de dentro en `cuerpo`. Las recetas guardadas se nombran con `receta` (porque `nombre` es el del bloque).

```json
{ "instrucciones": [
  { "nombre": "ir_a", "lugar": "fogon" },
  { "nombre": "echar", "objeto": "patatas" },
  { "nombre": "repetir", "veces": 3, "cuerpo": [ { "nombre": "remover" } ] },
  { "nombre": "repetir_hasta", "condicion": "patatas_doradas", "cuerpo": [ { "nombre": "remover" } ] },
  { "nombre": "si", "condicion": "fuego_encendido", "negada": true, "cuerpo": [ { "nombre": "encender_fuego" } ] },
  { "nombre": "si", "condicion": "tengo_objeto", "objeto": "plato", "cuerpo": [ { "nombre": "dar_la_vuelta" } ] },
  { "nombre": "aprender", "receta": "servir racion", "cuerpo": [ { "nombre": "emplatar" }, "…" ] },
  { "nombre": "usar_receta", "receta": "servir racion" }
] }
```

| Campo | Bloques |
|---|---|
| `lugar` | `ir_a`, `dejar` |
| `objeto` | `coger`, `echar` y la condición `tengo_objeto` |
| `segundos` | `esperar` |
| `veces` | `repetir` |
| `condicion`, `negada` | `repetir_hasta`, `si` |
| `cuerpo` | `repetir`, `repetir_hasta`, `si`, `aprender` |
| `receta` | `aprender`, `usar_receta` |

### Ruta en la traza

Cada paso lleva la **ruta** del bloque que lo ha producido, para que la web resalte el bloque exacto:
`[2, 0]` es el primer bloque dentro del tercero. Para el alumno se escribe desde 1 (`"3.1"`, `rutaComoTexto`).

```json
{ "indice": 3, "ruta": [5, 0], "vuelta": 2, "instruccion": { "nombre": "remover" },
  "antes": { "…": "…" }, "despues": { "…": "…" } }
```

- `vuelta`: dentro de un bucle, la vuelta del bucle más interior (desde 1).
- `resultado`: los `si` y los `repetir_hasta` dan un paso al comprobar su condición, con `true` o `false`
  (y sin cambiar el estado). Un `repetir_hasta` da uno por vuelta y otro al final, cuando se cumple.
- `llamada`: en los pasos de una receta guardada, la ruta del `usar_receta` que la ha llamado; su `ruta` es la
  del bloque dentro de su `aprender`.
- `repetir` no da paso propio. `aprender` y `usar_receta` dan uno sin cambiar el estado.
- `instruccion` es el bloque **sin** su `cuerpo`.
- El `error` lleva también la `ruta` y, si faltan estructuras obligatorias, `estructurasQueFaltan`.

## Base de datos (Tiger Data)

```sql
usuarios(id uuid, nombre_usuario, nombre_visible, rol, hash_contrasena, auth0_sub, creado_en)  -- V2
instrucciones_profesor(id, alumno_id, profesor_id, texto, creado_en)                 -- V4 (vale la más reciente)
intentos(id, alumno_id, receta_id, programa jsonb, traza jsonb, exito, creado_en)   -- V3, hypertable
fallos(intento_id, alumno_id, receta_id, tipo_error, paso, mensaje, concepto,
       creado_en, bloque)                                                 -- V3, hypertable; bloque en V6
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
- `concepto` del fallo (`intentos/Conceptos.kt`): cada tipo de error tiene una lista de conceptos posibles y se
  elige el primero que trabaje la receta. `precondicion_no_cumplida` → precondiciones o secuencia; `vaso_roto` →
  precondiciones; `vaso_derramado` e `instruccion_desconocida` → secuencia; `lugar_equivocado` → programa o
  secuencia; `manos_ocupadas` y `objeto_no_disponible` → secuencia; `comida_quemada` → bucle; `tortilla_rota` →
  condicion; `bucle_sin_fin` → bucle o funcion; `objetivo_no_cumplido` → medir, condicion, bucle, funcion o
  secuencia. Si faltan estructuras obligatorias, el de la estructura: `repetir`/`repetir_hasta` → bucle,
  `si` → condicion, `aprender`/`usar_receta` → funcion.
- `bloque` (V6): el bloque donde falla, como lo ve el alumno (`"6.1"`). Solo en la tortilla: con bucles, el índice
  del paso cambia según las vueltas; el bloque no. El resumen de la clase y los agregados del alumno agrupan
  por bloque cuando lo hay. V6 también amplía el `CHECK` de `tipo_error` con los tipos nuevos.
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
    vacía o si pasa de 400 caracteres (`tutor/Filtro.kt`). Cada mundo tiene sus raíces: en la tortilla, las
    16 acciones («ve a», «coge», «échalo», «remueve», «voltéala», «sirve»…).
  - En la tortilla el programa va numerado por bloques (`6.1. remover`) y el prompt dice el bloque y la vuelta
    donde falla. El servidor los saca volviendo a ejecutar el último intento fallido (el simulador es
    determinista). Si la receta sale bien pero falta la estructura de la misión (`FALTA USAR`), Gemini y las
    predefinidas explican el concepto (para qué sirve un bucle, una condición o una función) sin decir dónde
    ponerla.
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
  por tipo de error y nivel (`tutor/Predefinidas.kt`), para que la demo nunca se quede colgada: 3 por cada
  tipo de error, 9 propias de la tortilla para los errores que comparte con el vaso y 9 para cuando falta una
  estructura (bucle, condición, función).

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
