# Usuarios de prueba

Para entrar en la aplicación sin Auth0 mientras desarrollamos.

| Usuario | Nombre visible | Rol | Contraseña |
|---|---|---|---|
| `profe` | Profe Marta | profesor | `Cocina-Profe-2026` |
| `ana` | Ana | alumno | `Cocina-Alumno-2026` |
| `luis` | Luis | alumno | `Cocina-Alumno-2026` |
| `sara` | Sara | alumno | `Cocina-Alumno-2026` |

El nombre de usuario no distingue mayúsculas (`Ana` = `ana`).

## Cómo se crean

- El servidor los crea **al arrancar** si `LOGIN_PRUEBA_ACTIVO=true` (valor por defecto) y las
  migraciones se han aplicado. Lo hace `server/src/main/kotlin/cocina/server/usuarios/UsuariosDePrueba.kt`.
- En la base de datos solo se guarda el **hash bcrypt** (coste 12) de la contraseña, nunca el texto.
- Solo se crean los que faltan: si un usuario ya existe, no se toca (tampoco su contraseña).
- No están en ninguna migración, así que una base de datos nueva con `LOGIN_PRUEBA_ACTIVO=false`
  no los tendrá nunca.

## Datos de demo

Con `DATOS_DEMO=true` los tres alumnos tienen una historia de intentos, fallos y pistas para enseñar el panel
del profesor. Se prepara con `./gradlew :server:recargarDemo`, que borra la actividad pero **nunca los usuarios**.
Ver [`DEMO.md`](DEMO.md).

## Cómo probarlos

- Desde el IDE: `server/requests.http` → "Login del profesor" y "¿Quién soy?".
- El contrato de la API (qué enviar y qué devuelve) está en [`docs/API.md`](API.md).

## ⚠️ En una demo pública

Estas contraseñas están publicadas en el repositorio: con el login de prueba activo, **cualquiera
puede entrar como profesor**. En un servidor accesible desde internet pon `LOGIN_PRUEBA_ACTIVO=false`:
`POST /api/auth/login` deja de existir (404) y ya no se crean estos usuarios. Los que ya estuvieran
en la base de datos seguirían ahí, pero sin login local no hay forma de entrar con ellos.

## Cambiar o añadir usuarios de prueba

Edita la lista de `UsuariosDePrueba.kt` y esta tabla a la vez. Para cambiar la contraseña de uno
que ya existe hay que borrarlo antes de la base de datos (`DELETE FROM usuarios WHERE nombre_usuario = '…'`),
porque al arrancar no se sobrescriben.
