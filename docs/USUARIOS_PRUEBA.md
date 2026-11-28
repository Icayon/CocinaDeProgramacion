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
ya no se crean estos usuarios y, si además `REGISTRO_ACTIVO=false`, `POST /api/auth/login` deja de
existir (404). Los que ya estuvieran en la base de datos seguirían ahí: si el registro sigue abierto, el
login también, así que bórralos (ver "Registro" más arriba).

## Registro desde la pantalla de login (solo para la demo)

Además de estos usuarios, cualquiera puede **crearse una cuenta** de alumno o de profesor con
`POST /api/auth/registro` (contrato en [`API.md`](API.md#post-apiauthregistro--crear-una-cuenta-solo-para-la-demo)).
No hace falta ningún código, ni siquiera para ser profesor. Es temporal hasta Auth0 (decisión D15).

- **Cómo se usa:** en la web, pestaña **Registrarse** de la pantalla de login: usuario (3–30 letras sin
  acentos, números o `_`), nombre visible, contraseña (mínimo 8) y rol. Se entra directamente.
  Desde el IDE: `server/requests.http` → "Registro".
- **Después** se entra con `POST /api/auth/login`, igual que con los usuarios de prueba. El login existe
  mientras esté activo el login de prueba **o** el registro.
- **Los nuevos alumnos** aparecen en el panel del profesor con todo a cero hasta que hagan algún intento.
  `./gradlew :server:recargarDemo` no borra a nadie, pero sí la actividad de todos (también la suya).

Interruptores (en el `.env`, ver `.env.example`):

| Variable | Por defecto | Qué hace |
|---|---|---|
| `REGISTRO_ACTIVO` | `true` | Con `false`, `POST /api/auth/registro` no existe (404) |
| `REGISTRO_PROFESOR_ACTIVO` | `true` | Con `false`, solo se registran alumnos (403 al pedir el rol profesor) |
| `REGISTRO_LIMITE_POR_IP` | `10` | Registros por dirección IP cada 15 minutos (en memoria; `0` lo desactiva) |

⚠️ Con el registro de profesores abierto, **cualquiera puede ver todos los alumnos** como profesor; el servidor
lo avisa con un WARN al arrancar. En una demo accesible desde internet pon `REGISTRO_PROFESOR_ACTIVO=false`
(o `REGISTRO_ACTIVO=false`). Si apagas el login de prueba pero dejas el registro, el login sigue existiendo:
borra antes los usuarios de prueba de la base de datos, porque sus contraseñas son públicas.

Para borrar usuarios de prueba que hayas registrado (primero su actividad, que apunta al usuario):
```sql
DELETE FROM usuarios WHERE nombre_usuario IN ('…', '…');
```

## Cambiar o añadir usuarios de prueba

Edita la lista de `UsuariosDePrueba.kt` y esta tabla a la vez. Para cambiar la contraseña de uno
que ya existe hay que borrarlo antes de la base de datos (`DELETE FROM usuarios WHERE nombre_usuario = '…'`),
porque al arrancar no se sobrescriben.
