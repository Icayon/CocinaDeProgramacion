# Changelog

Registro de todos los cambios del proyecto, del más reciente al más antiguo.
Formato: fecha · autor · qué cambió y por qué.

## 2026-11-28 · Eidur + Claude Code — rama `feat/prototipo-cocina-palabras`

### Añadido
- **Prototipo `prototipos/cocina-palabras/`** ("La Cocina que Escucha"): juego independiente en un
  solo HTML con Three.js donde el alumno escribe órdenes en español y un cocinero 3D hace una tortilla
  de patatas. Sirve para probar la analogía receta = programa antes de llevarla a `web/`; no toca
  `web/`, `shared/` ni `server/`.
  - 5 niveles, uno por concepto: secuencia, programa (varias órdenes en un mensaje), bucles
    («remueve 3 veces», «espera hasta que…»), condiciones («si … , …») y funciones («aprende nombre: …»).
  - `acciones.json`: acciones, vocabulario, condiciones y estructuras con formato de *function
    declarations*, para que más adelante Gemini traduzca el texto del alumno a esas mismas llamadas.
  - `niveles.json`: pasos, reto y explicación de cada nivel y textos del chef.
  - Chef Bigotes (una rata) en el chat: explica cada concepto, da pistas y avisa de lo bloqueado.
  - Ticket de comanda que se imprime y se rompe, carteles de logros y chat flotante.
  - `cuarto.html`: la primera prueba (mover un personaje por una habitación con palabras).
  - `HISTORIAL.md`: cada pedido y lo que se hizo, versión a versión.
- Los dos commits que se hicieron mientras se creaba el prototipo se conservan en la rama, con su
  fecha original.
- **Funciones con un botón**: junto a cada orden que sale bien aparece «Guardar»; con un nombre pasa
  a «Mis recetas» (botón que la repite entera, o escribir su nombre). Se conservan entre partidas.
- **Deshacer** (botón, Ctrl+Z o «deshaz»): vuelve al estado de antes de la última orden, hasta 30
  órdenes atrás; las deshechas salen tachadas.
- **24 trucos** con animación y frases propias (voltereta, moonwalk, pollo, robot, desmayo, cohete…),
  «hazme reír» para uno al azar y logros por coleccionarlos. Acción `truco` y lista `trucos` en
  `acciones.json`.

### Cambiado
- **Nivel 5 (funciones)**: en vez de escribir «aprende nombre: …», hay dos comensales (Ana y Luis).
  Se sirve la ración de Ana, se guarda esa orden con «Guardar» y se reutiliza para Luis. Para ello
  hay dos platos y la tortilla se reparte en dos raciones. El usuario veía el «aprende …» poco intuitivo.
- Coger algo que ya se tiene en la mano ya no cuenta como error.
- **Cocinero literal**: las acciones ya no caminan solas hasta su sitio. Cada orden ocurre donde está
  el cocinero; si no es el sitio, responde «Aquí no hay huevos», «Aquí no está la sartén»… y el chef
  dice dónde está. Coger necesita las manos libres. Las instrucciones de los niveles incluyen los
  movimientos («ve a la despensa, coge las patatas, ve a la encimera, córtalas»).
- Echar algo lejos del fogón lo tira al suelo: charcos de aceite o huevo visibles («limpia el suelo»)
  y patatas que se pueden recoger. Dejar sin mueble delante deja en el suelo.
- La nevera se abre y se cierra a mano y se queda abierta si no se cierra (paso nuevo en el nivel 1
  y aviso del chef). Acciones nuevas en `acciones.json`: `abrir`, `cerrar`, `limpiar`, `volver`.
  No entiende «ahí» ni «llevar» y explica por qué.
- Chef Bigotes lleva el logo de JetBrains en la barriga.
- Deshacer también recupera la nevera, los charcos y lo que había en el suelo.
- **Nivel 3 nuevo: Variables** (ahora hay 6 niveles). Pizarra en la pared donde se apuntan
  («pizcas = 2») y salero en la despensa; el nombre de la variable sirve donde iría un número
  (sal, veces de un bucle, segundos de espera). Antes del nivel 3 no se pueden crear.
- **Literalidad estricta**: si la orden no dice dónde o qué, el cocinero no lo adivina. «echa el
  aceite» sin «en la sartén» va al suelo, «bate los huevos» sin «en el cuenco» los casca fuera,
  «deja X» sin sitio lo deja en el suelo, «remueve» sin decir qué remueve el aire y «dale la vuelta»
  sin «a la tortilla» hace que se gire él. Las instrucciones de los niveles lo dicen todo.
- **Pantalla de desastre** con «Reiniciar el nivel» y «Deshacer el último paso» para errores sin
  arreglo: huevos perdidos, sal sin cantidad o de más, plato con ración en el suelo, tortilla quemada.
- **«Guardar» bloqueado** (gris, con candado) hasta el nivel de funciones; las recetas guardadas y
  «aprende …» tampoco funcionan antes.
- El ticket ya no tiene barra de impresora: baja desde arriba y lleva una badge roja «ROMPER»; roto,
  queda un trocito con la badge «IMPRIMIR COMANDA».
- El chef se llama **Little JetMouse**: gorro con el degradado de JetBrains y «JB_» discreto en la
  cinta, en lugar del logo pegado en la barriga.

## 2026-11-28 · Ivan + Claude Code — rama `feat/fase1-simulador`

### Añadido
- **Simulador determinista** en `shared/` (Kotlin Multiplatform, solo depende de kotlinx.serialization):
  - `Mundo.kt`: estado de la mano (posición, abierta, qué sujeta, levantada, inclinada), el vaso
    (posición, ml) y la cazuela (ml).
  - `Programa.kt`: las 8 instrucciones básicas (`moverMano(destino)`, `abrirMano`, `cerrarMano`,
    `levantarMano`, `bajarMano`, `inclinarMano`, `enderezarMano`, `esperar(segundos)`).
  - `Receta.kt`: receta con id, título, mundo inicial, objetivo e instrucciones disponibles.
  - `Simulador.kt`: `ejecutar(receta, programa)` devuelve la traza con el estado antes y después de
    cada paso. Reglas: coger el vaso solo con la mano abierta en el vaso, inclinar solo con el vaso,
    no arrastrar el vaso sin levantarlo, se derrama si se inclina fuera de la cazuela, se rompe si se
    suelta levantado, 50 ml por segundo de espera. La ejecución se para en el primer error.
  - `Traza.kt`: tipos de error `instruccion_desconocida`, `precondicion_no_cumplida`, `vaso_derramado`,
    `vaso_roto` y `objetivo_no_cumplido`, cada uno con un mensaje corto en español.
  - `Exportado.kt`: `ejecutarJson(recetaJson, programaJson)` exportado a JavaScript (`@JsExport`) para
    que la web anime sin llamar al servidor. No lanza excepciones con JSON mal formado.
- 25 tests (`SimuladorTest.kt`) de cada regla, del programa correcto de 200 ml (11 pasos) y del JSON.
  Pasan en JVM y en JS (Node).
- `docs/ARQUITECTURA.md`: reglas del simulador y formato JSON de la receta, el programa y la traza.

### Cambiado
- `shared/build.gradle.kts`: plugin de serialización, `kotlinx-serialization-json` como `api`
  (el servidor también usa los tipos) y `nodejs()` para los tests de JS. Se mantienen `browser()` y
  `binaries.library()` para la web; los tests de navegador se desactivan para no necesitar Chrome.
- `kotlin-js-store/yarn.lock`: actualizado por las dependencias de los tests en Node (mocha).

### Quitado
- El ejemplo `Saludo.kt` y su test.

## 2026-11-28 · Ivan + Claude Code — rama `feat/usuarios-prueba`

### Cambiado
- `scripts/publicar.ps1` adjunta a Entire, en cada subida, las sesiones de Claude lanzadas desde
  JetBrains Air (las que tienen `entrypoint` `cli`) que han trabajado en el proyecto desde el commit
  anterior. Motivo: dentro de Air los hooks de Entire no llegan a ejecutarse, y la sesión del login
  no se grabó sola. Las sesiones de la app de escritorio no se adjuntan nunca (D12) y los correos
  salen tapados (D13). La sesión del login ya se adjuntó a mano al commit `cbcc154`.

### Añadido
- **Inicio de sesión con usuario y contraseña**, preparado para añadir Auth0 después (decisión D14).
  - `POST /api/auth/login` `{usuario, contrasena}` → token JWT (HS256, 8 horas) + datos del usuario.
    Credenciales incorrectas: 401 con el mismo mensaje exista o no el usuario, y con el mismo tiempo de
    respuesta (bcrypt contra un hash ficticio). 400 si falta algún campo, 503 si la base de datos no responde.
  - `GET /api/auth/yo` → datos del usuario del token, leídos de la base de datos (un usuario borrado
    deja de entrar aunque su token no haya caducado).
  - Plugin Authentication de Ktor con el proveedor JWT `"local"`. Las rutas usan `conUsuario { … }`
    y `soloProfesor { … }` (401 sin token válido, 403 con otro rol); para Auth0 basta con registrar
    un proveedor `"auth0"` y añadirlo a la lista, sin tocar las rutas.
- **Migración V2** `usuarios`: `id` uuid, `nombre_usuario` único, `nombre_visible`, `rol`
  (`alumno`/`profesor`), `hash_contrasena` (nulo para Auth0), `auth0_sub` único, `creado_en`, y una
  restricción que exige al menos una forma de entrar. Aplicada en Tiger (`cocina-de-programacion`).
- **Usuarios de prueba** (1 profesor y 3 alumnos), creados al arrancar si `LOGIN_PRUEBA_ACTIVO=true`,
  con bcrypt coste 12. Solo se crean los que faltan. Creados en Tiger y comprobado que solo hay hashes.
- Variables nuevas: `JWT_SECRET` (**obligatoria**, mínimo 32 caracteres; el servidor no arranca sin ella)
  y `LOGIN_PRUEBA_ACTIVO` (`true` por defecto; con `false` el login no existe y no se crean usuarios).
- Dependencias: `ktor-server-auth` y `ktor-server-auth-jwt` 3.6.2, `at.favre.lib:bcrypt` 0.10.2.
- Tests: 18 de autenticación (login correcto y fallido, token inválido, caducado o de otra clave,
  usuario borrado, rutas de profesor, CORS, bcrypt) y 2 más de configuración. 35 en total en `server`.
- `server/requests.http`: login de profesor y alumna (guardan el token), `/yo`, contraseña mala y token falso.
- `docs/API.md`: contrato de la API para la web. `docs/USUARIOS_PRUEBA.md`: usuarios y contraseñas.

### Cambiado
- CORS permite la cabecera `Authorization`, para que la web pueda mandar el token.
- `docs/ARQUITECTURA.md`: `usuarios` sustituye a `students`, nueva sección "Autenticación",
  nombres de tablas en español a partir de ahora y rutas de `auth` en la tabla de la API.
- `docs/PARA_COMPANEROS.md`: cómo generar `JWT_SECRET` y qué hacer si falta. `README.md`: enlaces a los nuevos documentos.

### Notas
- Cada uno tiene que añadir `JWT_SECRET` (y opcionalmente `LOGIN_PRUEBA_ACTIVO`) a su `.env`.
- Las contraseñas de prueba son públicas: en una demo abierta, `LOGIN_PRUEBA_ACTIVO=false`.

## 2026-11-28 · Ivan + Claude Code — rama `chore/puerto-8081`

### Cambiado
- Puerto por defecto del servidor: de **8080 a 8081**, porque en el equipo de Ivan el 8080 lo ocupa
  un servicio de Windows.
  - `Config.kt`: `PORT` vale `8081` si no está definido (y su test en `ConfigTest.kt`).
  - `.env.example`: `PORT=8081` y `VITE_API_URL=http://localhost:8081`.
  - `server/http-client.env.json`: `host` pasa a `http://localhost:8081`.
- Quien ya tenga su `.env` tiene que cambiar esas dos líneas a mano (el `.env` no se sube).
- Comprobado: tests de `server` y `shared` en verde y servidor arrancado en el 8081
  (`/api/health` → ok, `/api/health/db` → up contra Tiger).
- `scripts/publicar.ps1`: al abrir o actualizar el pull request muestra solo su enlace
  (antes enseñaba un texto de ayuda que `gh` añade a su salida).
- **Entire solo graba las sesiones de Claude lanzadas desde JetBrains Air** (decisión D12):
  - `.claude/settings.json`: los 10 hooks de Entire empiezan con
    `if [ "$CLAUDE_CODE_ENTRYPOINT" = "claude-desktop" ]; then exit 0; fi;`, así que las sesiones
    de la app de escritorio de Claude (revisión y apoyo) no se graban.
  - Las sesiones de Air no se grababan porque sus hooks usan `sh` y IntelliJ no lo encontraba:
    en el equipo de Ivan se añadió `C:\Program Files\Git\bin` al PATH del usuario.
  - Probado con una sesión simulada: con origen `cli` (Air) Entire la enlaza al siguiente commit;
    con origen `claude-desktop` se ignora.
  - Efecto secundario: `entire status` ya no lista "Claude Code" entre los agentes, porque busca los
    hooks con su texto original. Es esperable; los hooks siguen funcionando.
- **Entire tapa los correos electrónicos** de las sesiones antes de guardarlas: regla
  `redaction.custom_redactions.correo_electronico` en `.entire/settings.json`. Cualquier correo pasa a
  `REDACTED` (Entire no permite elegir otro texto). Es una regla genérica: no contiene el correo de nadie.
- Limpieza del historial de Entire:
  - Borrados los 3 checkpoints que había grabado la sesión de la app de escritorio (commits `0df2691`,
    `aea09ff` y `e0e4023`); esos commits conservan su línea `Entire-Checkpoint`, que ya no apunta a nada.
  - Adjuntadas con `entire session attach` las 2 sesiones de Claude en Air que no se habían grabado:
    la del esqueleto, enlazada al merge del pull request #1 (`d168837`), y la del puerto, enlazada a
    `99b16f9`. Comprobado en los checkpoints subidos: ningún correo, 57 datos tapados en el primero.

## 2026-11-28 (noche) · Ivan + Claude Code — rama `feat/backend-esqueleto`

### Añadido
- **Proyecto Gradle** (Kotlin DSL, wrapper 9.9.3, JDK 21) en la raíz con dos módulos y versiones
  centralizadas en `gradle/libs.versions.toml` (Kotlin 2.4.21, Ktor 3.6.2, kotlinx.serialization 1.13.0,
  Exposed 1.6.1, HikariCP 7.1.0, PostgreSQL JDBC 42.7.15, Flyway 13.13.0, dotenv-kotlin 6.5.1, Logback 1.6.8).
- **`shared/`**: Kotlin Multiplatform con objetivos `jvm` y `js { browser(); binaries.library() }` y
  definiciones TypeScript. Por ahora solo un ejemplo `saludo()` con `@JsExport` y su test.
  `kotlin-js-store/yarn.lock` (generado por Gradle) se sube para fijar las dependencias de JS.
- **`server/`**: Ktor (Netty) que depende de `shared`.
  - `Config`: lee el `.env` de la raíz con dotenv-kotlin (las variables del sistema tienen prioridad).
    `GEMINI_API_KEY` y `DATABASE_URL` son obligatorias: si faltan, el servidor no arranca y dice cuáles.
    `GEMINI_MODEL`, `PORT` y `CLIENT_URL` tienen valores por defecto. Las claves no aparecen nunca en los logs.
  - `DATABASE_URL` de Tiger (`postgres://usuario:clave@host…`) se convierte a JDBC, con usuario y
    contraseña aparte y decodificados (URL-decode) por si tienen caracteres especiales.
  - Pool HikariCP de 5 conexiones con `connectionTimeout` de 5 s; Exposed sobre ese pool.
  - Flyway con la migración `V1__inicial.sql` (vacía) en `server/src/main/resources/db/migration`.
  - Si la base de datos no responde, el servidor arranca igualmente y lo avisa en el log (pensado para la demo).
  - JSON con kotlinx.serialization y CORS que solo permite `CLIENT_URL`.
  - `GET /api/health` → `{"status":"ok"}` y `GET /api/health/db` → `SELECT 1` (200 `db: up` o 503 `db: down`).
  - Mensaje claro si el puerto está ocupado.
  - Tests: configuración y conversión de `DATABASE_URL` (10) y rutas de salud y CORS (5).
- `.idea/runConfigurations/Servidor.xml`: configuración "Servidor" (ejecuta `:server:run`).
- `server/requests.http` + `server/http-client.env.json`: pruebas de los endpoints con el HTTP Client del IDE.
- `docs/AGENTES.md`: registro de las tareas hechas con agentes de IA.

### Cambiado
- `scripts/publicar.ps1`, búsqueda de secretos más precisa:
  - Vigila **todos** los valores del `.env` cuyo nombre contiene `KEY`, `SECRET`, `PASSWORD`, `TOKEN` o
    `DATABASE_URL` (también el futuro `JWT_SECRET`). Si alguno aparece en cualquier archivo, incluidos los
    tests, bloquea siempre.
  - Los patrones con forma de clave (`AIza…`, `postgres://usuario:contraseña@…`, `sk-…`, claves privadas)
    bloquean en el código, pero en los tests solo avisan: ahí son datos de mentira para probar
    (el bloqueo anterior lo provocaban las contraseñas falsas de `ConfigTest.kt`).
  - Dice en qué archivo y línea está el problema, sin mostrar el valor.
  - Probado con un remoto local: pasa un test con contraseña falsa (con aviso); bloquea un patrón de clave
    en el código, la contraseña real en un test y un `JWT_SECRET` real en el código.

### Base de datos
- Primera migración aplicada en Tiger (`cocina-de-programacion`): se crea `flyway_schema_history`
  con una línea base 0 y la V1. Flyway usa `baselineOnMigrate` porque Tiger instala de serie
  extensiones en el esquema `public` (timescaledb, pg_stat_statements…) y sin eso se niega a migrar.

### Notas
- En el equipo de Ivan el puerto 8080 ya lo usa otro programa; para probar se arrancó con `PORT=8081`.

### Eliminado
- `server/.gitkeep` y `shared/.gitkeep` (las carpetas ya tienen contenido).

## 2026-11-28 (tarde)

### Cambiado
- Frontend: de Compose Multiplatform a **Vite + TypeScript + Three.js** con Blockly (decisión D11).
  El servidor Ktor y el simulador en `shared/` siguen en Kotlin; `shared` se compilará también a JavaScript.
- `docs/STACK.md`, `docs/ARQUITECTURA.md` (nuevas secciones "Cocina en 3D" y "Cómo llega el simulador a la web"),
  `README.md` y `docs/FLUJO_DE_TRABAJO.md` actualizados; la carpeta del frontend pasa a ser `web/`.
- `.gitignore`: bloque para Node/Vite (`node_modules/`, `dist/`, `.vite/`, `*.tsbuildinfo`).
- `.env.example` y `.env`: `CLIENT_URL` pasa a `http://localhost:5173` (Vite) y vuelve `VITE_API_URL`
  (solo direcciones públicas).

### Añadido
- `docs/PARA_COMPANEROS.md`: guía de puesta en marcha para el resto del equipo, con resolución de problemas
  y un prompt para su agente de IA.

### Repositorio
- Primer push de la plantilla y la documentación a `Icayon/CocinaDeProgramacion`, encima del historial
  existente. Se conserva la configuración de Entire ya subida (`.entire/`, `.claude/settings.json`,
  `.agents/hooks.json`, con Claude Code y Antigravity) y se borra `client/.gitkeep` (el frontend vive en `web/`).
- `scripts/publicar.ps1`: la búsqueda de secretos ignora el propio script y los ejemplos de documentación
  con contraseñas de mentira (`CONTRASEÑA`, `password`, `xxxx`), sin dejar de detectar las reales.

## 2026-11-28

### Añadido
- Estructura inicial del repositorio: `shared/`, `server/`, `levels/` (`composeApp/` lo generará el asistente KMP).
- `.gitignore` para Kotlin, Gradle, IntelliJ y secretos (`.env`, `.entire/settings.local.json`).
- `.env.example`: plantilla con `GEMINI_API_KEY`, `DATABASE_URL`, `GEMINI_MODEL`, `PORT`, `CLIENT_URL`, `APP_ENV`.
- Documentación: `README.md`, `docs/STACK.md`, `docs/ARQUITECTURA.md`, `docs/DECISIONES.md`, `docs/FLUJO_DE_TRABAJO.md`.
- `scripts/publicar.ps1`: sube cambios con comprobación de secretos, commit, push y pull request.
  Probado contra un remoto local: bloquea en `main`, sin CHANGELOG, con claves del `.env` o con patrones
  de claves (`AIza…`, cadenas `postgres://usuario:contraseña@`), y sube correctamente cuando todo está bien.
- `.gitattributes`: saltos de línea LF para todo el equipo (CRLF solo en scripts de Windows).

### Infraestructura
- Servicio de Tiger Cloud `cocina-de-programacion` (plan gratuito, `us-east-1`, TimescaleDB 2.32.1;
  pgvector y pgvectorscale disponibles sin activar).
- MCP de Tiger instalado para Claude Code.

### Cambiado
- Stack: de PERN (TypeScript) a todo Kotlin (Compose Multiplatform web + Ktor + shared). Ver D5 en `docs/DECISIONES.md`.
- `.gitignore` y `.env.example` adaptados de Node/Vite a Kotlin/Gradle; se elimina la variable `VITE_API_URL` y la carpeta `client/`.
