# API del servidor

Contrato entre el servidor Ktor y la web. Se amplía en cada tarea: si cambias un endpoint,
actualiza también este documento.

## Convenciones

- **Dirección**: `VITE_API_URL` (en desarrollo `http://localhost:8081`). Todas las rutas empiezan por `/api`.
- **JSON** en las peticiones (`Content-Type: application/json`) y en las respuestas.
  Los campos que el servidor no conoce se ignoran; los campos `null` no se envían.
- **CORS**: solo se aceptan peticiones del navegador desde `CLIENT_URL` (`http://localhost:5173`).
- **Errores**: siempre con la misma forma y un mensaje en español para mostrar al usuario:
  ```json
  { "error": "Usuario o contraseña incorrectos" }
  ```

| Código | Significado |
|---|---|
| 400 | La petición está mal formada (falta un campo, no es JSON…) |
| 401 | Falta el token, no es válido o ha caducado → volver a la pantalla de inicio de sesión |
| 403 | El token es válido pero el rol no tiene permiso (p. ej. un alumno en una ruta de profesor) |
| 404 | La ruta no existe |
| 409 | Conflicto con lo que ya hay (p. ej. ese nombre de usuario ya existe) |
| 429 | Demasiadas peticiones: esperar los segundos de la cabecera `Retry-After` |
| 503 | La base de datos no responde: reintentar en unos segundos |
| 500 | Error inesperado del servidor |

## Autenticación

1. La web llama a `POST /api/auth/login` (o a `POST /api/auth/registro`, que crea la cuenta) y recibe un **token** (JWT).
2. En cada petición protegida lo manda en la cabecera:
   ```
   Authorization: Bearer <token>
   ```
3. El token caduca a las **8 horas** (`caducaEn`). Con un 401 hay que volver a pedir el inicio de sesión.

Recomendación para la web: guardar el token en memoria o en `sessionStorage` (se borra al cerrar
la pestaña), no en `localStorage`. El token no se descifra en la web: los datos del usuario vienen
en la respuesta del login y en `GET /api/auth/yo`.

```ts
const respuesta = await fetch(`${import.meta.env.VITE_API_URL}/api/auth/yo`, {
  headers: { Authorization: `Bearer ${token}` },
});
if (respuesta.status === 401) { /* volver al inicio de sesión */ }
```

Más adelante habrá un segundo modo de entrar (**Auth0**). Las rutas y la cabecera serán las mismas:
solo cambiará de dónde sale el token.

### Tipo `Usuario`

```json
{
  "id": "8c4cf2c7-3981-49cd-b4bb-3e7202d5714a",
  "usuario": "profe",
  "nombre": "Profe Marta",
  "rol": "profesor"
}
```

| Campo | Tipo | Descripción |
|---|---|---|
| `id` | string (UUID) | Identificador del usuario |
| `usuario` | string | Nombre de usuario (en minúsculas) |
| `nombre` | string | Nombre para mostrar en la interfaz |
| `rol` | `"alumno"` \| `"profesor"` | Qué puede hacer |

## Endpoints

### `POST /api/auth/login` — iniciar sesión con usuario y contraseña

Existe si el servidor tiene `LOGIN_PRUEBA_ACTIVO=true` o `REGISTRO_ACTIVO=true` (si los dos son
`false`, 404). Sirve para los usuarios de prueba ([`USUARIOS_PRUEBA.md`](USUARIOS_PRUEBA.md)) y para
los que se han registrado.

Petición:
```json
{ "usuario": "profe", "contrasena": "Cocina-Profe-2026" }
```
(`contrasena` sin ñ.)

Respuesta **200**:
```json
{
  "token": "eyJhbGciOiJIUzI1NiIs…",
  "caducaEn": "2026-11-28T23:35:10Z",
  "usuario": { "id": "8c4c…", "usuario": "profe", "nombre": "Profe Marta", "rol": "profesor" }
}
```
`caducaEn` es una fecha ISO 8601 en UTC.

Errores:
- **401** `{"error":"Usuario o contraseña incorrectos"}`: el mismo mensaje si el usuario no existe
  o si la contraseña es incorrecta.
- **400** si falta `usuario` o `contrasena`.

### `POST /api/auth/registro` — crear una cuenta (solo para la demo)

Registro **abierto**: cualquiera puede crearse una cuenta de alumno o de profesor, sin código.
Es solo para hacer pruebas en la demo y desaparecerá cuando llegue Auth0 (decisión D15).
Solo existe si el servidor tiene `REGISTRO_ACTIVO=true` (valor por defecto; si no, 404).

Petición:
```json
{ "usuario": "nuria_g", "nombre": "Nuria", "contrasena": "una-contrasena-larga", "rol": "alumno" }
```

| Campo | Regla |
|---|---|
| `usuario` | 3–30 caracteres: letras sin acentos, números y `_`. Se guarda **en minúsculas** (`Nuria_G` = `nuria_g`) y no puede existir ya |
| `nombre` | Nombre visible, 1–40 caracteres (se quitan los espacios de los lados) |
| `contrasena` | 8–72 **bytes** en UTF-8 (límite de bcrypt; una letra con acento o la ñ ocupa 2). Se guarda solo su hash bcrypt |
| `rol` | `"alumno"` o `"profesor"` |

Respuesta **201**: lo mismo que el login, `{token, caducaEn, usuario}`. La web guarda el token y el
usuario entra directamente, sin volver a pedir la contraseña.

Errores (en este orden):
- **429** `{"error":"Demasiados registros desde esta dirección. Espera unos minutos."}`, con la cabecera
  `Retry-After` (segundos). Límite: `REGISTRO_LIMITE_POR_IP` registros (10 por defecto) por dirección IP cada
  15 minutos. Cuentan todas las peticiones a esta ruta, también las que fallan.
- **400** con el campo que hay que corregir, para marcarlo en el formulario:
  ```json
  { "error": "La contraseña debe tener de 8 a 72 bytes (las letras con acento o la ñ ocupan 2)", "campo": "contrasena" }
  ```
  `campo` es `usuario`, `nombre`, `contrasena` o `rol`; si el cuerpo no es JSON, no viene `campo`.
- **403** `{"error":"El registro de profesores está cerrado: solo se pueden registrar alumnos"}`: rol
  `profesor` con `REGISTRO_PROFESOR_ACTIVO=false`.
- **409** `{"error":"Ese nombre de usuario ya existe"}`.
- **503** si la base de datos no responde.

**Nota para la web:** pantalla de login con una pestaña **Registrarse** y elección de rol (alumno /
profesor). Campos: usuario, nombre visible, contraseña (mínimo 8) y rol. Con 201 se entra directamente;
con 400 se marca el campo de `campo` y se muestra `error`; con 403 se deja elegir solo «alumno».
Con 404 el registro está cerrado: se oculta la pestaña.

```ts
const r = await fetch(`${import.meta.env.VITE_API_URL}/api/auth/registro`, {
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify({ usuario, nombre, contrasena, rol }),
});
if (r.status === 404) { ocultarPestanaRegistro(); return; }   // registro cerrado: sin cuerpo JSON
const cuerpo = await r.json();
if (r.status === 201) { guardarSesion(cuerpo.token, cuerpo.usuario); }
else if (r.status === 400) { marcarCampo(cuerpo.campo, cuerpo.error); }
else { mostrarError(cuerpo.error); }   // 403, 409, 429, 503
```

Un usuario recién registrado aparece en el panel del profesor con todo a cero; el estudio con IA
devuelve 409 hasta que tenga algún intento.

### `GET /api/auth/yo` — quién soy 🔒

Cabecera `Authorization: Bearer <token>`. Sirve para comprobar al cargar la web si el token
guardado sigue valiendo.

Respuesta **200**: un [`Usuario`](#tipo-usuario).
Errores: **401** `{"error":"Token no válido o caducado"}`.

### `GET /api/health` — el servidor está vivo

Respuesta **200** `{"status":"ok"}`.

### `GET /api/health/db` — la base de datos responde

Respuesta **200** `{"status":"ok","db":"up"}` o **503** `{"status":"error","db":"down","error":"…"}`.

## Recetas e intentos

> **Nota para la web:** usa `ejecutarJson` (el simulador de `shared/` compilado a JavaScript) para
> **animar al instante**, sin esperar al servidor, y `POST /api/intentos` para **guardar y validar**.
> La respuesta de `POST /api/intentos` es la que vale: el servidor vuelve a ejecutar el programa
> con el mismo simulador y no se fía de lo que diga la web.

```ts
const { receta, programaInicial } = await (await fetch(`${API}/api/recetas/pinche_1_patata`, { headers })).json();
// programa: lo que ha montado el alumno en Blockly (al empezar, programaInicial).
// 1) Animar ya: la receta va tal cual a ejecutarJson.
const traza = JSON.parse(cocina.shared.ejecutarJson(JSON.stringify(receta), JSON.stringify(programa)));
animar(traza);
// 2) Guardar y validar (solo alumnos).
const r = await fetch(`${API}/api/intentos`, {
  method: "POST",
  headers: { ...headers, "Content-Type": "application/json" },
  body: JSON.stringify({ recetaId: receta.id, programa }),
});
const { exito, fallosEnEstaReceta } = await r.json();
```

Los formatos de receta, programa y traza están en [`ARQUITECTURA.md`](ARQUITECTURA.md#formato-json-frontera-con-la-web).
Las recetas se leen de `levels/*.json` al arrancar el servidor (carpeta configurable con `NIVELES_DIR`).

### `GET /api/recetas` — lista de recetas 🔒

Cualquier rol. Respuesta **200**, ordenada por `id`:
```json
[
  { "id": "pinche_1_patata", "titulo": "Cortar una patata", "conceptos": ["secuencia"], "mundo": "tortilla" },
  { "id": "pinche_2_huevos", "titulo": "Batir los huevos", "conceptos": ["secuencia"], "mundo": "tortilla" },
  { "id": "pinche_3_cocinar", "titulo": "A cocinar", "conceptos": ["secuencia"], "mundo": "tortilla" }
]
```
`mundo`: `"tortilla"` (la cocina 3D del prototipo; ahora las tres misiones de pinche `pinche_1_patata`,
`pinche_2_huevos` y `pinche_3_cocinar`) o `"vaso"` (el robot del vaso: el servidor lo sigue sabiendo ejecutar,
pero en `levels/` ya no hay recetas del vaso). La web elige la escena según este campo.

**Misiones personales**: a un alumno se le añaden, **después del catálogo**, las misiones personales que su
profesor le ha **publicado** (de la más antigua a la más nueva), con `"personal": true`. Las del catálogo no
llevan el campo. Se juegan igual: `GET /api/recetas/{id}`, `POST /api/intentos` y `POST /api/pistas` aceptan su id.
```json
{ "id": "personal_54c5a6f1", "titulo": "La patata de Ana", "conceptos": ["secuencia"], "mundo": "tortilla", "personal": true }
```

Las recetas de la tortilla traen además, en `GET /api/recetas/{id}`, `rango` («pinche»), `nivel`, `concepto` (como lo ve el
alumno: «Secuencia») y `chef` con `explicacion`, `analogia` y `fin` (los textos del chef (Little JetMouse) de `niveles.json`).
Su formato, los bloques con estructura y la ruta de la traza están en
[`ARQUITECTURA.md`](ARQUITECTURA.md#mundo-de-la-tortilla).

### `GET /api/recetas/{id}` — una receta 🔒

Cualquier rol. Respuesta **200**: la receta tal como está en el archivo (para pasarla a `ejecutarJson`)
y el programa con el que empieza el alumno (en las misiones de pinche, vacío). La solución nunca se envía.
```json
{
  "receta": {
    "id": "pinche_1_patata",
    "titulo": "Cortar una patata",
    "mundo": "tortilla",
    "rango": "pinche",
    "chef": { "explicacion": "…", "analogia": "…", "fin": "…" },
    "subobjetivos": [ "…" ],
    "objetivo": { "patatasCortadas": true, "manosVacias": true },
    "instruccionesDisponibles": ["ir_a", "coger", "dejar", "cortar"],
    "conceptos": ["secuencia"]
  },
  "programaInicial": { "instrucciones": [] }
}
```
Errores: **404** `{"error":"Esa receta no existe"}`. Una misión personal (`personal_…`) solo la pueden pedir
su alumno (cuando está publicada) y los profesores (también en borrador, para probarla); a cualquier otro, 404.
En `POST /api/intentos` y `POST /api/pistas`, el id de una misión personal que no es del alumno (o que aún es
borrador) también da 404.

### `POST /api/intentos` — guardar y validar un intento 🔒 (solo alumnos)

Petición:
```json
{ "recetaId": "pinche_1_patata", "programa": { "instrucciones": [ { "nombre": "ir_a", "lugar": "despensa" }, "…" ] } }
```

El servidor ejecuta el programa con el simulador, guarda el intento en `intentos` y, si falla,
el fallo en `fallos`. Respuesta **200** (también cuando el programa falla: un fallo del cocinero no es un error de la API):
```json
{
  "intentoId": "276c951b-93ed-4241-b19d-27cae797051c",
  "traza": {
    "recetaId": "pinche_1_patata",
    "pasos": [ "… uno por instrucción ejecutada; el último lleva el error …" ],
    "mundoFinal": { "cocinero": { "lugar": "encimera", "manos": "patatas" }, "…": "…" },
    "objetivoCumplido": false,
    "error": { "tipo": "precondicion_no_cumplida", "mensaje": "Tengo las patatas en la mano: así no puedo cortarlas. Primero déjalas en la tabla.", "paso": 3, "ruta": [3] }
  },
  "exito": false,
  "fallosEnEstaReceta": 1
}
```

| Campo | Tipo | Descripción |
|---|---|---|
| `intentoId` | string (UUID) | Id del intento guardado |
| `traza` | Traza | La traza calculada por el servidor (misma forma que la de `ejecutarJson`, del mundo de la receta: en la tortilla los pasos llevan `ruta`, `vuelta`, `resultado`…) |
| `exito` | boolean | `true` si cumple el objetivo (igual que `traza.objetivoCumplido`) |
| `fallosEnEstaReceta` | number | Intentos fallidos del alumno en esta receta, contando este |

Una instrucción que no existe no es un 400: es un intento fallido con `instruccion_desconocida`.

Errores:
- **400** si falta `recetaId` o `programa`, si el programa no tiene la forma `{"instrucciones": [...]}`
  o si tiene más de 200 bloques, contando los que van dentro de bucles, condiciones y recetas guardadas.

Un programa de la tortilla que cumple la receta pero no usa la estructura de la misión (por ejemplo
`repetir 3 { remover }` en una misión de bucles que pide `repetir_hasta`; ahora no hay ninguna en `levels/`) es un intento fallido con
`objetivo_no_cumplido`, `"estructurasQueFaltan": ["repetir_hasta"]` en el error y el mensaje
«La receta sale bien, pero esta misión es para practicar los bucles: usa «repetir hasta».».
- **401** sin token válido; **403** `{"error":"Solo para el rol alumno"}` con el token de un profesor.
- **404** `{"error":"Esa receta no existe"}`.
- **503** si Tiger no responde (el intento no se ha guardado: se puede reintentar).

## Tutor

### `POST /api/pistas` — pedir una pista 🔒 (solo alumnos)

Da una pista sobre el **último intento fallido** del alumno en la receta. La escribe Gemini, que nunca
decide si el programa está bien (eso ya lo ha hecho el simulador) y nunca da la solución.
En la tortilla la pista de nivel 3 dice qué **bloque** revisar («Revisa el bloque 6.1: …»). Si el programa
cumple la receta pero no usa la estructura de la misión, la pista explica ese concepto (qué es un bucle, una
condición o una función) sin decir dónde ponerla.
Cuantos más fallos lleva el alumno en esa receta, más directa es la pista:

| Fallos del alumno en la receta | `nivel` | Cómo es la pista |
|---|---|---|
| 1–2 | 1 | Una pregunta general que le haga pensar |
| 3–4 | 2 | Más concreta, sobre el tipo de error |
| 5 o más | 3 | Le dice qué paso revisar (como mucho nombra una instrucción) |

Si Gemini falla, tarda más de 10 segundos o su pista se parece demasiado a la solución (nombra 3 o
más instrucciones), el servidor responde con una **pista predefinida** (`"origen": "predefinida"`).
La petición no se queda colgada nunca. Cada pista se guarda en la tabla `pistas`.

Petición:
```json
{ "recetaId": "pinche_1_patata" }
```

Respuesta **200**:
```json
{
  "pista": "Cada acción necesita que antes se cumpla algo. ¿Qué tenía que estar preparado antes de ese bloque?",
  "nivel": 1,
  "concepto": "secuencia",
  "origen": "gemini"
}
```

| Campo | Tipo | Descripción |
|---|---|---|
| `pista` | string | Texto para mostrar al alumno, en español |
| `nivel` | 1 \| 2 \| 3 | Lo directa que es la pista |
| `concepto` | string \| ausente | Concepto de la receta con el que tiene que ver el error (`secuencia`, `precondiciones`, `medir`, `programa`, `bucle`, `condicion`, `funcion`) |
| `origen` | `"gemini"` \| `"predefinida"` | Quién la ha escrito |

Errores:
- **400** si falta `recetaId`.
- **401** sin token válido; **403** `{"error":"Solo para el rol alumno"}` con el token de un profesor.
- **404** `{"error":"Esa receta no existe"}`.
- **409** `{"error":"Aún no tienes ningún intento fallido en esta receta: prueba tu programa y, si el robot se equivoca, pide una pista."}`:
  el alumno no ha fallado nunca en esa receta. Lo normal es que la web solo muestre el botón de pista
  después de un `POST /api/intentos` con `"exito": false`.
- **503** si Tiger no responde.

```ts
const r = await fetch(`${API}/api/pistas`, {
  method: "POST",
  headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
  body: JSON.stringify({ recetaId: "pinche_1_patata" }),
});
if (r.status === 409) { /* todavía no hay fallos: no hay nada que explicar */ }
const { pista, nivel } = await r.json();
```

## Repaso del alumno («Revisar mis tareas»)

El alumno pide que Gemini revise **todas sus misiones**: qué hace bien, qué le cuesta y un consejo. Le habla de tú y
**nunca le da la solución** (cada texto pasa el mismo filtro que las pistas; si Gemini da la solución, tarda más de 15 s
o responde mal, el repaso se calcula solo con los datos). Gemini recibe sus datos agregados y las órdenes que dio hasta
cada fallo; ni su nombre ni las notas del profesor. **No se guarda en la base de datos**: el servidor recuerda solo el
último de cada alumno, en memoria, para el PDF (al reiniciar el servidor hay que pedirlo otra vez).

### `POST /api/alumno/repaso` — revisar mis tareas 🔒 (solo alumnos)

Sin cuerpo. Respuesta `200`:
```json
{
  "origen": "gemini",
  "resumen": "Has resuelto «Cortar una patata», pero te atascaste antes.",
  "loQueHacesBien": ["Vas a la despensa y coges la patata sin problemas."],
  "loQueTeCuesta": ["En «Cortar una patata» intentas cortar con la patata todavía en la mano."],
  "consejo": "¿Qué tiene que pasar con la patata antes de poder cortarla?",
  "creadoEn": "2026-11-29T03:10:00Z"
}
```
`origen`: `gemini` o `datos` (sin IA). Listas de 0 a 3 frases; `consejo`, una. Errores: `409` si aún no ha jugado
ninguna misión, `429` si pide otro antes de 30 s (cada repaso llama a Gemini), `403` para profesores. Tarda unos segundos.

### `GET /api/alumno/repaso/pdf` — descargar mi último repaso en PDF 🔒 (solo alumnos)

Devuelve `application/pdf` con `Content-Disposition: attachment; filename=Repaso_<Nombre>_<AAAA-MM-DD>.pdf` (nombre sin
tildes). Hoja A4: «Repaso de tus misiones», nombre y fecha, «Cómo vas», «Lo que haces bien», «Lo que te cuesta» y «Un
consejo». `404` si todavía no ha pedido ningún repaso (o se reinició el servidor). Como lleva el token, desde la web se
descarga con `fetch` y un enlace temporal:

```ts
const r = await fetch(`${API_URL}/api/alumno/repaso/pdf`, { headers: { Authorization: `Bearer ${token}` } });
const nombre = /filename="?([^";]+)"?/.exec(r.headers.get('Content-Disposition') ?? '')?.[1] ?? 'Repaso.pdf';
const a = Object.assign(document.createElement('a'), { href: URL.createObjectURL(await r.blob()), download: nombre });
a.click();
URL.revokeObjectURL(a.href);
```

## Panel del profesor

Todas las rutas de `/api/profesor/…` son **solo para el rol profesor**: devuelven **401** sin token
válido y **403** `{"error":"Solo para el rol profesor"}` con el token de un alumno.
De momento cualquier profesor ve a todos los alumnos (la relación profesor–alumno llegará más adelante).

La IA ayuda al profesor a **decidir**, no decide por él: el estudio da opciones, y el resumen de la
clase no usa IA. Las fechas van en ISO 8601 UTC. `paso` es el índice del paso, como en la traza (0, 1, 2…).

Con un `{id}` que no es un UUID o que no es de un alumno: **404** `{"error":"Ese alumno no existe"}`.

### `GET /api/profesor/alumnos` — lista de alumnos 🔒

Respuesta **200**, ordenada por nombre:
```json
[
  {
    "id": "f4405cfa-4ff8-4dc1-bc06-ce80f744f4fa",
    "usuario": "ana",
    "nombre": "Ana",
    "intentos": 2,
    "fallos": 1,
    "recetasResueltas": 1,
    "ultimoIntento": "2026-11-28T16:28:34.165784Z",
    "instruccion": { "texto": "Frases cortas y ejemplos de la cocina de casa.", "creadoEn": "2026-11-28T17:07:10.993797Z" }
  },
  { "id": "e8081f1f-…", "usuario": "luis", "nombre": "Luis", "intentos": 0, "fallos": 0, "recetasResueltas": 0 }
]
```
`ultimoIntento` e `instruccion` no aparecen si el alumno no tiene.

### `GET /api/profesor/alumnos/{id}` — detalle de un alumno 🔒

Respuesta **200**:
```json
{
  "alumno": { "id": "f4405cfa-…", "usuario": "ana", "nombre": "Ana", "rol": "alumno" },
  "instruccion": { "texto": "…", "creadoEn": "…" },
  "intentos": [
    { "id": "2545…", "recetaId": "pinche_1_patata", "exito": true, "creadoEn": "…",
      "programa": { "instrucciones": [ "…" ] }, "traza": { "pasos": [ "…" ], "objetivoCumplido": true, "…": "…" } }
  ],
  "fallos": [
    { "intentoId": "276c…", "recetaId": "pinche_1_patata", "tipo": "precondicion_no_cumplida", "paso": 3, "bloque": "4",
      "mensaje": "Tengo las patatas en la mano: así no puedo cortarlas. Primero déjalas en la tabla.", "concepto": "secuencia", "creadoEn": "…" }
  ],
  "pistas": [
    { "recetaId": "pinche_1_patata", "intentoId": "276c…", "nivel": 1, "pista": "Cada acción necesita que antes se cumpla algo…",
      "concepto": "secuencia", "origen": "predefinida", "creadoEn": "…" }
  ],
  "estudios": [ { "…": "como en POST …/estudio" } ],
  "resumen": { "intentos": 2, "fallos": 1, "porTipoDeError": [ { "clave": "precondicion_no_cumplida", "veces": 1 } ], "…": "…" }
}
```
- `intentos`: los **50 más recientes**, del más nuevo al más antiguo, con `programa` y `traza` en el mismo
  formato que `ejecutarJson`: la web puede **repetir la animación** sin volver a ejecutar nada.
- `fallos`, `pistas` y `estudios`: del más nuevo al más antiguo. En la tortilla cada fallo lleva además
  `"bloque": "6.1"` (dónde falla, como lo ve el alumno).
- `resumen`: los mismos datos agregados que recibe Gemini para el estudio (ver abajo).

### `PUT /api/profesor/alumnos/{id}/instrucciones` — instrucción para Gemini sobre un alumno 🔒

Petición:
```json
{ "texto": "Le cuesta leer: frases muy cortas y ejemplos de la cocina de casa." }
```
Guarda una instrucción nueva: **desde ese momento**, las pistas de ese alumno la tienen en cuenta
(vale la más reciente; las anteriores se quedan como historial). Gemini sigue sin poder dar la solución
aunque la instrucción se lo pida.

Respuesta **200**: `{ "texto": "…", "creadoEn": "2026-11-28T17:07:10.993796700Z" }`.
Errores: **400** si `texto` está vacío o pasa de 1000 caracteres.

### `POST /api/profesor/alumnos/{id}/estudio` — estudio del alumno con IA 🔒

Sin cuerpo. Gemini recibe **solo datos agregados** del alumno (intentos y fallos por receta, por tipo de
error, por paso y por concepto, las pistas por nivel y la instrucción actual del profesor). Nunca recibe
trazas, programas ni el nombre del alumno. El estudio se guarda en la tabla `estudios`.

Respuesta **200** (ejemplo real de la prueba con `gemini-3.1-flash-lite`):
```json
{
  "id": "7c531074-450e-44c6-9c65-9409b7b93c01",
  "origen": "gemini",
  "resumen": "El alumno ha completado con éxito la misión de cortar la patata tras dos intentos. …",
  "dificultades": ["Intenta cortar con la patata aún en la mano (bloque 4).", "…"],
  "fortalezas": ["Logró resolver la receta en su segundo intento.", "…"],
  "recomendaciones": ["Una opción es repasar el concepto de secuencia lógica mediante ejemplos cotidianos…", "…"],
  "creadoEn": "2026-11-28T17:07:19.249872Z"
}
```
- `recomendaciones` son **opciones** para el profesor («Podrías…», «Una opción es…»), no órdenes.
- `origen`: `"gemini"`, o `"datos"` si Gemini falla, tarda más de 10 s o responde algo que no vale (resumen
  vacío, sin recomendaciones, textos demasiado largos). Entonces el estudio se calcula **sin IA**, solo con los
  datos, p. ej. `"resumen": "Ha hecho 3 intentos en 1 receta(s) y ha resuelto 1. Tiene 2 fallos."`.

Errores: **409** `{"error":"Este alumno aún no tiene intentos: no hay datos para hacer un estudio."}`.

### `GET /api/profesor/clase` — resumen de la clase, sin IA 🔒

Por cada receta: cuántos alumnos la han intentado y resuelto, y los **5 fallos más repetidos** (tipo y paso),
ordenados por cuántos alumnos distintos los tienen. Es lo que permite ver «8 alumnos fallan en el mismo paso».

Respuesta **200**:
```json
{
  "alumnos": 3,
  "recetas": [
    {
      "recetaId": "pinche_1_patata",
      "titulo": "Cortar una patata",
      "alumnosQueLaIntentan": 3,
      "alumnosQueLaResuelven": 3,
      "fallosMasRepetidos": [
        { "tipo": "precondicion_no_cumplida", "paso": 3, "bloque": "4",
          "mensaje": "Tengo las patatas en la mano: así no puedo cortarlas. Primero déjalas en la tabla.", "alumnos": 3, "veces": 3 },
        { "tipo": "objeto_no_disponible", "paso": 4, "bloque": "5",
          "mensaje": "¿Con qué? Para cortar necesito el cuchillo en la mano.", "alumnos": 1, "veces": 1 }
      ]
    }
  ]
}
```
`alumnos` (en cada fallo) son alumnos distintos; `veces`, el total. `mensaje` es el más frecuente de ese fallo.

En la tortilla los fallos se agrupan por **bloque** en vez de por paso (con bucles, el número de paso cambia según
las vueltas que dé cada alumno; el bloque no). Entonces el fallo lleva `bloque` y `paso` es el más frecuente.
Con los datos de demo, en `pinche_2_huevos`:
```json
{ "recetaId": "pinche_2_huevos", "titulo": "Batir los huevos", "alumnosQueLaIntentan": 3, "alumnosQueLaResuelven": 2,
  "fallosMasRepetidos": [
    { "tipo": "precondicion_no_cumplida", "paso": 5, "bloque": "6",
      "mensaje": "Tengo los huevos en la mano: así no puedo batirlos. Primero déjalos junto al cuenco.", "alumnos": 2, "veces": 4 }, "…" ] }
```

## Misiones personales (panel del profesor)

Un profesor crea misiones **solo para un alumno**, con la IA. Hay dos formas:
1. **A partir de los datos del alumno** («un ejercicio sobre lo que falla»): Gemini recibe los mismos datos
   agregados que el estudio. Si Gemini falla, la misión se hace **sin IA** con una plantilla elegida por el
   fallo más frecuente del alumno (cortar sin cuchillo o con la patata en la mano, batir, manos ocupadas, sitio
   equivocado, cocinar…).
2. **Descrita por el profesor** con sus palabras (qué verá el alumno, las instrucciones y lo que tiene que hacer).
   Necesita Gemini.

La IA nunca escribe el nivel: devuelve un borrador sencillo (título, textos del chef, cómo empieza la cocina,
objetivo, acciones, la solución y los pasos de la comanda). El servidor lo convierte en una receta como las de
`levels/`, **calcula cuándo está hecho cada paso de la comanda simulando la solución** y comprueba que la solución
cumple el objetivo (si no, se lo devuelve a Gemini con el error para que lo corrija, hasta dos veces).

Las misiones se crean como **borrador** (solo las ve el profesor); se pueden **retocar** pidiéndole cambios a la IA
y, al **publicarlas**, el alumno las ve en `GET /api/recetas` y las juega como las demás. Cada profesor ve y cambia
solo las misiones que ha creado él.

### Tipo `MisionPersonal`

```json
{
  "id": "personal_54c5a6f1",
  "alumnoId": "57b89028-8ce2-4a2f-939a-4d68365b594d",
  "origen": "profesor",
  "estado": "borrador",
  "titulo": "Cortar una patata",
  "creadaEn": "2026-11-29T02:36:40.509956400Z",
  "receta": {
    "id": "personal_54c5a6f1", "titulo": "Cortar una patata", "mundo": "tortilla", "rango": "personal", "nivel": 1,
    "concepto": "Secuencia", "conceptos": ["secuencia"],
    "chef": { "explicacion": "Un programa es una lista de instrucciones…", "analogia": "Receta = programa · Paso = instrucción", "fin": "¡Patata cortada! …" },
    "subobjetivos": [
      { "id": "paso_1", "texto": "Ir a la despensa", "ayuda": "ve a la despensa", "consejo": "Las patatas están en la despensa…",
        "cuando": { "cocinero.lugar": "despensa" } },
      { "id": "paso_4", "texto": "Dejar la patata", "consejo": "Con la patata en la mano no se puede cortar…", "oculto": true,
        "cuando": { "patatas.posicion": "encimera", "cocinero.manos": { "no": "patatas" } } },
      { "id": "paso_7", "texto": "Dejar el cuchillo", "ayuda": "deja el cuchillo", "consejo": "…", "cuando": "objetivo" }
    ],
    "mundoInicial": {},
    "objetivo": { "patatasCortadas": true, "manosVacias": true },
    "instruccionesDisponibles": ["ir_a", "coger", "dejar", "cortar"]
  },
  "solucion": { "instrucciones": [ { "nombre": "ir_a", "lugar": "despensa" }, "…" ] }
}
```
| Campo | Descripción |
|---|---|
| `origen` | `"estudio"` (Gemini, con los datos del alumno), `"plantilla"` (sin IA, porque Gemini falló) o `"profesor"` (Gemini, con la descripción del profesor) |
| `estado` | `"borrador"` o `"publicada"` |
| `publicadaEn` | Solo si está publicada |
| `receta` | La receta como en los archivos de `levels/` (con `subobjetivos` y `chef`): se puede pasar a `ejecutarJson` para previsualizarla |
| `solucion` | La solución (solo la ve el profesor; nunca se envía al alumno) |

Errores comunes: **404** `{"error":"Ese alumno no existe"}` (rutas con `{id}`) y **404**
`{"error":"Esa misión no existe"}` (rutas con `{misionId}`, también si es de otro profesor).

### `GET /api/profesor/alumnos/{id}/misiones` — misiones personales del alumno 🔒

Respuesta **200**: `[MisionPersonal]` creadas por este profesor, de la más nueva a la más antigua.

### `POST /api/profesor/alumnos/{id}/misiones/desde-estudio` — misión sobre lo que falla el alumno 🔒

Cuerpo `{}`. Respuesta **201** `MisionPersonal` en borrador, con `origen` `"estudio"` o, si Gemini falla, tarda
o no consigue una misión válida, `"plantilla"`. No da 503: siempre hay plantilla.

### `POST /api/profesor/alumnos/{id}/misiones` — misión descrita por el profesor 🔒

Petición:
```json
{ "descripcion": "Que corte la patata: primero dejarla en la tabla y luego coger el cuchillo. Sin decirle los pasos." }
```
Respuesta **201** `MisionPersonal` en borrador con `origen` `"profesor"`.
Errores: **400** si `descripcion` no tiene entre 10 y 2000 caracteres; **503**
`{"error":"La IA no está disponible ahora mismo: inténtalo de nuevo en unos minutos."}`; **422**
`{"error":"No se ha podido hacer una misión que funcione (…). Prueba a describirla de otra forma."}`.

### `POST /api/profesor/misiones/{misionId}/retocar` — pedirle cambios a la IA 🔒

Petición: `{ "peticion": "Que no salga el paso de coger el cuchillo en la comanda" }` (de 3 a 1000 caracteres).
Respuesta **200** `MisionPersonal` actualizada (mismo id, sigue en borrador).
Errores: **400**, **404**, **409** `{"error":"Esta misión ya está publicada: no se puede retocar."}`, **503** y **422** como arriba.

### `POST /api/profesor/misiones/{misionId}/publicar` — publicar para el alumno 🔒

Sin cuerpo. Respuesta **200** `MisionPersonal` con `"estado": "publicada"` y `publicadaEn`. Desde ese momento el
alumno la ve en `GET /api/recetas`. Publicar una ya publicada no cambia nada.

### `DELETE /api/profesor/misiones/{misionId}` — borrar 🔒

Respuesta **204**. El alumno deja de verla; sus intentos en ella se quedan en su historial.
