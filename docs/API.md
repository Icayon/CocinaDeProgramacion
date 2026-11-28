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
| 503 | La base de datos no responde: reintentar en unos segundos |
| 500 | Error inesperado del servidor |

## Autenticación

1. La web llama a `POST /api/auth/login` y recibe un **token** (JWT).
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

Solo existe si el servidor tiene `LOGIN_PRUEBA_ACTIVO=true` (si no, 404). Usuarios en
[`USUARIOS_PRUEBA.md`](USUARIOS_PRUEBA.md).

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
const { receta, programaInicial } = await (await fetch(`${API}/api/recetas/verter_200ml`, { headers })).json();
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
  { "id": "verter_200ml", "titulo": "Echa 200 ml de agua en la cazuela", "conceptos": ["secuencia", "precondiciones"] }
]
```

### `GET /api/recetas/{id}` — una receta 🔒

Cualquier rol. Respuesta **200**: la receta tal como está en el archivo (para pasarla a `ejecutarJson`)
y el programa con el que empieza el alumno, que **tiene un error a propósito**. La solución nunca se envía.
```json
{
  "receta": {
    "id": "verter_200ml",
    "titulo": "Echa 200 ml de agua en la cazuela",
    "mundoInicial": { "mano": { "posicion": "reposo", "…": "…" }, "vaso": { "posicion": "mesa", "ml": 250 }, "cazuela": { "ml": 0 } },
    "objetivo": { "cazuelaMl": 200, "vasoPosicion": "mesa", "manoPosicion": "reposo" },
    "instruccionesDisponibles": ["moverMano", "abrirMano", "…"],
    "conceptos": ["secuencia", "precondiciones"]
  },
  "programaInicial": { "instrucciones": [
    { "nombre": "moverMano", "destino": "vaso" },
    { "nombre": "cerrarMano" },
    { "nombre": "levantarMano" },
    { "nombre": "inclinarMano" },
    "…"
  ] }
}
```
Errores: **404** `{"error":"Esa receta no existe"}`.

### `POST /api/intentos` — guardar y validar un intento 🔒 (solo alumnos)

Petición:
```json
{ "recetaId": "verter_200ml", "programa": { "instrucciones": [ { "nombre": "moverMano", "destino": "vaso" }, "…" ] } }
```

El servidor ejecuta el programa con el simulador, guarda el intento en `intentos` y, si falla,
el fallo en `fallos`. Respuesta **200** (también cuando el programa falla: un fallo del robot no es un error de la API):
```json
{
  "intentoId": "276c951b-93ed-4241-b19d-27cae797051c",
  "traza": {
    "recetaId": "verter_200ml",
    "pasos": [ "… uno por instrucción ejecutada; el último lleva el error …" ],
    "mundoFinal": { "mano": { "…": "…" }, "vaso": { "posicion": "mano", "ml": 0 }, "cazuela": { "ml": 0 } },
    "objetivoCumplido": false,
    "error": { "tipo": "vaso_derramado", "mensaje": "Has inclinado el vaso fuera de la cazuela y el agua se ha derramado.", "paso": 3 }
  },
  "exito": false,
  "fallosEnEstaReceta": 1
}
```

| Campo | Tipo | Descripción |
|---|---|---|
| `intentoId` | string (UUID) | Id del intento guardado |
| `traza` | Traza | La traza calculada por el servidor (misma forma que la de `ejecutarJson`) |
| `exito` | boolean | `true` si cumple el objetivo (igual que `traza.objetivoCumplido`) |
| `fallosEnEstaReceta` | number | Intentos fallidos del alumno en esta receta, contando este |

Una instrucción que no existe no es un 400: es un intento fallido con `instruccion_desconocida`.

Errores:
- **400** si falta `recetaId` o `programa`, si el programa no tiene la forma `{"instrucciones": [...]}`
  o si tiene más de 200 instrucciones.
- **401** sin token válido; **403** `{"error":"Solo para el rol alumno"}` con el token de un profesor.
- **404** `{"error":"Esa receta no existe"}`.
- **503** si Tiger no responde (el intento no se ha guardado: se puede reintentar).

## Tutor

### `POST /api/pistas` — pedir una pista 🔒 (solo alumnos)

Da una pista sobre el **último intento fallido** del alumno en la receta. La escribe Gemini, que nunca
decide si el programa está bien (eso ya lo ha hecho el simulador) y nunca da la solución.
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
{ "recetaId": "verter_200ml" }
```

Respuesta **200**:
```json
{
  "pista": "¿Dónde tiene que estar el vaso justo en el momento en que cae el agua?",
  "nivel": 1,
  "concepto": "secuencia",
  "origen": "gemini"
}
```

| Campo | Tipo | Descripción |
|---|---|---|
| `pista` | string | Texto para mostrar al alumno, en español |
| `nivel` | 1 \| 2 \| 3 | Lo directa que es la pista |
| `concepto` | string \| ausente | Concepto de la receta con el que tiene que ver el error (`secuencia`, `precondiciones`…) |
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
  body: JSON.stringify({ recetaId: "verter_200ml" }),
});
if (r.status === 409) { /* todavía no hay fallos: no hay nada que explicar */ }
const { pista, nivel } = await r.json();
```

## Rutas de profesor

Las rutas solo para profesores (las de `/api/profesor/…`, cuando existan) devuelven **401** sin token
válido y **403** `{"error":"Solo para el rol profesor"}` con el token de un alumno.
