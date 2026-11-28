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

## Rutas de profesor

Las rutas solo para profesores (las de `/api/profesor/…`, cuando existan) devuelven **401** sin token
válido y **403** `{"error":"Solo para el rol profesor"}` con el token de un alumno.
