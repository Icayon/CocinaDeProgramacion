# Changelog

Registro de todos los cambios del proyecto, del más reciente al más antiguo.
Formato: fecha · autor · qué cambió y por qué.

## 2026-11-29 · Ivan + Claude Code — rama `docs/readme-web`

### Añadido
- **README: enlace a la web desplegada**, https://cookingcode.icayon.dev/ (enlace grande arriba, insignia «live demo» y
  junto al de Devpost, con el usuario de prueba para entrar).

## 2026-11-29 · Ivan + Claude Code — rama `feat/api-subdominio`

### Cambiado
- **Docker: la API pasa a su propio dominio**, `https://api.cookingcode.icayon.dev`, y la web se queda en
  `https://cookingcode.icayon.dev`. Así Traefik no tiene que repartir por ruta (quitaba el prefijo `/api`). Variable
  nueva `API_URL` (la web la graba al compilar); `PUBLIC_URL` queda solo para CORS. Guía actualizada en `docs/DOCKER.md`.

## 2026-11-29 · Ivan + Claude Code — rama `fix/web-raiz`

### Arreglado
- **Docker: la raíz de la web enseñaba la lista de archivos** en vez de la página. Sin `cleanUrls`, `serve` no busca
  `index.html` en `/`: `docker/serve.json` reescribe `/` a `/index.html` y desactiva el listado de carpetas.

## 2026-11-29 · Ivan + Claude Code — rama `feat/web-node`

### Cambiado
- **Docker: la web se sirve con Node** (`node:22-alpine` + `serve`, puerto 3000) en vez de nginx. El proxy de
  Coolify (Traefik) reparte por ruta: `/api` al servidor (8081, sin quitar el prefijo) y el resto a la web. Fuera
  `docker/nginx.conf`; nuevo `docker/serve.json` (sin `cleanUrls`, para no perder `?receta=` al redirigir, y caché
  larga para `assets/`). `CONFIAR_EN_PROXY` se puede cambiar desde Coolify. Guía actualizada en `docs/DOCKER.md`.

## 2026-11-29 · Ivan + Claude Code — rama `feat/docker`

### Añadido
- **Docker para Coolify** (Traefik delante), en `https://cookingcode.icayon.dev` con la API en `/api/`:
  `Dockerfile` con dos imágenes (`server`: API Ktor en Java 21; `web`: la web compilada en nginx, que reenvía
  `/api/` al servidor), `docker-compose.yml` (solo la web lleva dominio; el servidor no se publica; la base de datos
  sigue siendo Tiger Data), `docker/nginx.conf` (IP real del visitante desde Traefik), `.dockerignore` (el `.env`
  nunca entra en una imagen) y la guía `docs/DOCKER.md`. Variable nueva en `.env.example`: `PUBLIC_URL`.
- **`CONFIAR_EN_PROXY`** (servidor, `false` por defecto): detrás del nginx de Docker, el límite de registros por IP
  usa la IP real de `X-Real-IP` en vez de la de nginx (si no, todos compartirían el mismo límite). Con tests.

## 2026-11-29 · Ivan + Claude Code — rama `docs/readme-bonito`

### Añadido
- **README nuevo en inglés** (`README.md`): banner con Little JetMouse, animación con los nombres del equipo
  (Ivan, Eidur Prévost y Whattss), insignias, idiomas de la app (inglés, español y catalán), enlace a Devpost, qué
  hace para alumno y profesor, diagrama de arquitectura (imagen), tecnología, cómo ejecutarlo en local, cómo
  contribuir y los documentos del equipo. Serio en el contenido y con los comentarios de Little JetMouse para el humor.
  Todo en inglés: se quita la versión en español del README.
- **Licencia MIT** (`LICENSE`) para que cualquiera pueda seguir desarrollándolo.
- `docs/img/`: banner de 1280×640 (sirve también de vista previa al compartir el enlace), Little JetMouse en SVG sin
  el gorro «JB», `team.svg` (los nombres del equipo se escriben y se borran) y `architecture.png`.

## 2026-11-29 · Eidur + Claude Code — rama `fix/web-sin-decoracion` (`web/`)

### Quitado
- **Decoración del suelo del juego** (planta, saco, taburete y caja de cebollas): no gustaba. La cámara alejada y el suelo más largo se quedan.

## 2026-11-29 · Eidur + Claude Code — rama `feat/web-camara-suelo` (`web/`)

### Cambiado
- **Juego: cámara más alejada y más suelo** para que el chat quepa sin tapar la cocina. La vista llega a 10,4 unidades de alto (antes 8,4) y 17,6 de ancho, con el borde de arriba en el mismo sitio: lo que se gana es suelo por abajo. La cámara conserva su inclinación y el suelo pasa de 22 a 42 de fondo (mismas baldosas). Probado a 1366×768 y 1920×1080.
- **Decoración en el suelo de abajo**: una planta, un saco de patatas, un taburete y una caja de cebollas en la esquina inferior izquierda (a la derecha va el chat). Pequeños, de colores apagados y sin sombras, lejos de donde camina el cocinero: solo adorno, no se pueden usar ni tapan la cocina.

## 2026-11-29 · Eidur + Claude Code — rama `feat/web-alumno-sin-prueba` (`web/`)

### Cambiado
- **Zona de alumnos sin «Hacer prueba de nivel»**: se ocultan el botón y el texto «Comprueba qué tal programas…», pero se conserva su hueco bajo los rangos para que la interfaz quede limpia (`visibility:hidden`: no se ve, no se puede pulsar ni llegar con el tabulador). El código de la prueba sigue ahí por si se recupera.
- **«Repaso de tus misiones» debajo de las dos tarjetas** («Continuar» y «Notas del profesor»), a todo el ancho, en lugar de en la columna derecha.

## 2026-11-29 · Eidur + Claude Code — rama `feat/web-repaso-alumno` (`web/`)

### Cambiado
- **Zona de alumnos: «Revisar mis tareas»** en lugar de «Cosas a mejorar · Datos de ejemplo». El botón llama a `POST /api/alumno/repaso` (estado «Revisando tus misiones…») y enseña «Cómo vas», «Lo que haces bien», «Lo que te cuesta» y «Un consejo». Los errores del servidor (409 si aún no ha jugado, 429 si repite antes de 30 s) se enseñan tal cual. Después aparece «Descargar en PDF» (`GET /api/alumno/repaso/pdf`, con `fetch` y un enlace temporal). En es/ca/en. El repaso no se guarda: al recargar hay que pedirlo otra vez.
- `web/src/api/alumno.ts` nuevo (`pedirRepaso`, `descargarRepasoPdf`) y tipo `RepasoAlumno`.

## 2026-11-29 · Eidur + Claude Code — rama `feat/web-misiones-personales` (`web/`)

### Añadido
- **Misiones personalizadas en la ficha del alumno** (sala del profesorado): «Crear ejercicio sobre lo que falla» (`crearMisionDesdeEstudio`) y «Crear misión hablando con la IA» (`crearMision`). Cada misión se enseña con su explicación, los pasos de la comanda (`receta.subobjetivos`, marcando los ocultos) y la solución en un desplegable. En borrador: «Pedir cambios» (`retocarMision`), «Probar» (`index.html?receta=<id>`), «Publicar» y «Descartar»; ya publicada: «Probar» y «Descartar». Mientras la IA trabaja sale «La IA está creando la misión…» y se bloquean los botones que la llaman.
- **Replicar un nivel**: en «Crear misión hablando con la IA», un selector «Basada en el nivel (opcional)» con las misiones del catálogo. Si se elige una, el profesor solo escribe qué tiene que hacer distinto ese alumno; la web junta el objetivo, las acciones y los pasos del nivel con su texto en la descripción que recibe Gemini (máx. 2000 caracteres). Sin cambios en el servidor.
- **Estudio en PDF**: botón «Guardar en PDF» junto al estudio, con `guardarEstudioEnPdf`.

### Cambiado
- Títulos del estudio: «Lo que falla», «Lo que hace bien» y «Recomendación» (formato nuevo del servidor).
- **Zona de alumnos**: las misiones publicadas para el alumno (`personal: true`) salen aparte en «Misiones para ti» (es/ca/en) y no cuentan como Pinche.
- **Juego**: en una misión personal la comanda dice «MISIÓN PERSONAL» en vez de «MISIÓN n/N»; el total de las demás ya no cuenta las personales.

## 2026-11-29 · Eidur + Claude Code — rama `feat/web-profesor-sin-lateral` (`web/`)

### Cambiado
- **Sala del profesorado sin menú lateral**: se quitan «Seguimiento general» y «Clases» (datos de ejemplo) de la derecha, tanto en el panel de la clase como en la ficha del alumno; el contenido ocupa todo el ancho.
## 2026-11-29 · Eidur + Claude Code — rama `feat/web-login` (`web/`)

### Cambiado
- **Login de `web/` con el diseño pulido**: plano, sin sombras ni degradados, marca «Auth0» con el 0 en azul, pie abajo y fundido de entrada y salida (respeta «reducir movimiento»); el botón de estudiante queda enfocado (basta Intro). Sigue conectado al servidor: Entrar y Registrarse contra `POST /api/auth/login` y `/api/auth/registro`, con los mismos avisos de error.
- **Login en castellano, catalán e inglés**: botones de idioma en la tarjeta; toma el idioma de `cocina.ajustes` (el mismo que la zona de alumnos) o el del navegador, y guarda el elegido para que la zona de alumnos lo respete.

## 2026-11-29 · Ivan + Claude Code — rama `feat/web-chat` (`web/`, `shared/`, `levels/`, `server/`)

### Añadido
- **Repaso del alumno («Revisar mis tareas», solo servidor)**: `POST /api/alumno/repaso` — Gemini revisa todas las
  misiones del alumno y le dice, de tú, lo que hace bien, lo que le cuesta y un consejo, **sin darle la solución** (mismo
  filtro que las pistas; si no cumple, se calcula con los datos). Recibe sus datos agregados y las órdenes hasta cada
  fallo, sin su nombre ni las notas del profesor. Un repaso cada 30 s por alumno. `GET /api/alumno/repaso/pdf`
  descarga el último en PDF (`Repaso_<Nombre>_<AAAA-MM-DD>.pdf`), generado en el servidor sin librerías
  (`PdfSencillo`); CORS expone `Content-Disposition` para que la web lea el nombre. No se guarda en la base de datos.
  Va a sustituir «Cosas a mejorar · Datos de ejemplo» de la zona del alumno (la interfaz la hace el equipo web).
- **Misiones personales (servidor)**: el profesor crea misiones solo para un alumno con Gemini, a partir de sus
  datos («un ejercicio sobre lo que falla») o describiéndolas con sus palabras; las retoca pidiéndole cambios a la
  IA y las publica. La IA solo escribe un borrador sencillo (`BorradorMision`: textos del chef, cómo empieza la
  cocina, objetivo, acciones, solución y pasos de la comanda con `trasPaso`); el servidor lo convierte en una
  receta como las de `levels/` y **calcula cada `cuando` simulando la solución** (lo que cambia en la cocina en
  ese paso). Si la solución no cumple el objetivo, se le devuelve a Gemini el error exacto para que la corrija
  (hasta dos veces); si aun así no vale, 422. Sin Gemini, la misión «a partir de los datos» sale de 5 plantillas
  elegidas por el fallo más frecuente (cortar, batir, manos ocupadas, sitio equivocado, dorar); la descrita da 503.
  Rutas nuevas en `/api/profesor/alumnos/{id}/misiones…` y `/api/profesor/misiones/{misionId}/…`
  (`docs/API.md`); tabla `misiones_personales` (migración V7). El alumno ve las publicadas en `GET /api/recetas`
  con `"personal": true` y las juega con las rutas de siempre (`BuscadorRecetas` une catálogo y misiones); el
  detalle del alumno muestra sus títulos.
- **Funciones para el front, sin interfaz todavía** (las pantallas las hace el equipo web): en `web/src/api/profesor.ts`,
  `listarMisiones`, `crearMisionDesdeEstudio`, `crearMision`, `retocarMision`, `publicarMision` y `borrarMision`
  (tipos `MisionPersonal` y `RecetaResumen.personal` en `web/src/tipos/api.ts`); y `web/src/utils/estudioPdf.ts`,
  `guardarEstudioEnPdf(estudio, alumno, cifras?)`, que imprime solo el estudio y pone de nombre de archivo
  `Estudio_<Nombre>_<AAAA-MM-DD>` (en el diálogo, «Guardar como PDF»; sin librerías). Qué falta en el front y cómo
  engancharlo: `docs/FRONTEND.md`, «Pendiente en el front».

### Cambiado
- **Estudio del alumno como lo escribiría un profesor**: «Lo que falla» (con su nombre y el patrón: «Ana falla al cortar
  la patata: siempre coge el cuchillo antes de dejar la patata…»), «Lo que hace bien» y una sola «Recomendación».
  Gemini recibe, por cada fallo repetido, la misión, el bloque, el mensaje del simulador y hasta 3 ejemplos de las órdenes
  que dio el alumno hasta fallar (`ejemplosDeFallo`); escribe `{alumno}` y el servidor pone el nombre (que nunca se envía
  a Gemini). Tono sobrio, solo hechos de los datos; el servidor descarta lo que se pase de largo o use exclamaciones y usa
  el estudio sin IA, que sigue el mismo formato.
- **El juego de `web/` se maneja con un chat de texto**, como el prototipo, en vez del editor de bloques: cada orden
  («ve a la despensa y coge las patatas») pasa por un intérprete local (`web/src/interprete/local.ts`, hecho a partir del
  del prototipo con `web/public/acciones.json`) que la convierte en bloques de `shared/`; el simulador la ejecuta, se anima
  y el programa se va acumulando. «Deshacer», «reinicia», «pista», «ayuda», bucles, «si…» y recetas guardadas («Guardar» o
  «aprende X: …»). Si una orden falla, la cocina vuelve a como estaba antes. Las órdenes escritas mientras el cocinero se
  mueve esperan su turno.
- **Zona de alumnos y sala del profesorado con la estética sobria del prototipo** (`estilo.css` de JetBrains, sin
  degradados ni Google Fonts); se quitan el color del avatar y los ajustes de pistas y animaciones.
- **Logros, animaciones y velocidades del prototipo en el juego**: los 31 logros en carteles que salen de uno en uno,
  gestos de cada acción (cortar, batir, verter, dar la vuelta…), 24 trucos, andar a 2,4 unidades/s, «espera N» dura N
  segundos y la sartén se cocina poco a poco, vapor, medidor de cocción y charcos como en el prototipo.
- **Botón «Menú principal»** arriba a la izquierda; los logros cuelgan debajo, lejos de la rata.
- **Little JetMouse solo ayuda cuando fallas y la pulsas**: al fallar sale una «!» amarilla encima de su círculo; al
  pulsarla (o escribir «pista») dice qué ha pasado y qué falta, también de los pasos ocultos.
- **Pinche con tres misiones nuevas** (se borran las 7 anteriores, también las del vaso):
  `pinche_1_patata` (cortar una patata paso a paso: despensa → coger → tabla → dejar → cuchillo → cortar → soltar el
  cuchillo), `pinche_2_huevos` (coger el huevo de la nevera y batirlo; abrir, llevar y dejar quedan ocultos) y
  `pinche_3_cocinar` (sal al bol, aceite a la sartén y cocinar la tortilla entera, con todos los pasos de la cocción
  ocultos). Cada misión trae `subobjetivos` que la comanda va tachando y que la rata usa para aconsejar.
- **Simulador (`shared/`)**: cuchillo (empieza en la tabla de cortar) y salero (en la despensa); cortar exige la patata
  en la tabla y el cuchillo en la mano; batir, los huevos dejados junto al bol; la sal se echa en el bol y pasa a la
  tortilla; objetivos nuevos `manosVacias` y `salEnTortilla`.
- **Servidor**: datos de demo, tests y `requests.http` rehechos para las tres misiones de pinche (22 intentos, 15 fallos
  y 8 pistas); el prompt del tutor conoce los objetivos nuevos.
- `web/vite.config.ts`: Vite vuelve a empaquetar el simulador cuando se recompila `shared/` (antes se quedaba con el viejo
  en su caché).

### Eliminado
- **Carpetas sin uso fuera del repositorio**: `prototipos/` (el prototipo `cocina-palabras`, ya integrado en `web/`),
  `web/src/editor/` (el editor de bloques, sustituido por el chat) y `web/public/niveles.json` (las misiones vienen del
  servidor). Siguen en el historial de git (commit `3d105bf`). README, `docs/ARQUITECTURA.md` y `docs/FRONTEND.md`
  dicen ya que el prototipo está retirado.

## 2026-11-29 · Eidur + Claude Code — rama `feat/web-rata` (`web/`)

### Cambiado
- **Little JetMouse en `web/` como en el prototipo**: círculo fijo arriba a la derecha con su cabeza (el gorro asoma) y un bocadillo que no mueve el círculo. No habla sola: tras **dos intentos fallidos** en la receta (`fallosEnEstaReceta` de `POST /api/intentos`) ofrece una pista («Sí, dame una pista» / «No, gracias»), que pide a `POST /api/pistas` y muestra en el bocadillo. Pulsarla también pide pista (al profesor le dice que son para alumnos).
- El panel derecho del chat pasa a **«Avisos de la misión»** (explicación, errores del simulador, felicitaciones), sin la rata.
- No se migran los utensilios, los verbos nuevos ni las partes del nivel 1: dependen de `shared/` y `levels/` o del chat de texto, que `web/` no tiene (ver `docs/FRONTEND.md`, diferencias 12 y 13).

## 2026-11-29 · Eidur + Claude Code — rama `feat/pasos-minimos-y-partes` (prototipo)

### Cambiado
- **Nivel 1 en tres partes con ayuda decreciente**: patatas (la franja del chat dice qué hacer), huevos (solo dónde ir) y cocción (solo el objetivo: fuego encendido y aceite en la sartén, que antes eran del nivel 2). El nivel 2 pasa a ser llevar la sal al fogón en una sola orden y el nivel 3 solo la echa. La rata sigue dando las órdenes completas si se le pide.
- **El círculo de la rata ya no se mueve** al salir el bocadillo.
- **Pasos mínimos con utensilios**: cuchillo y batidor en la encimera, espátula en el fogón. Cortar exige las patatas en la encimera y el cuchillo en la mano; batir, huevos y cuenco en la encimera y el batidor en la mano; remover y dar la vuelta, la espátula (dar la vuelta ya no usa un plato). Solo hay una mano, así que hay que soltar cada cosa antes de coger otra.
- **Más formas de decir cada orden**: «ves/vas a…», «coje», «levanta», «suelta», «posa», «trocea», «parte», «mezcla», «revuelve», «tira … en la sartén», y sitios como «reserva», «almacén», «bancada» o «vitro». Soltar sin decir dónde sigue dejándolo en el suelo.
- **«deja X» solo deja X**: antes soltaba lo que llevara en la mano aunque fuera otra cosa.
- Estos cambios son del **prototipo**; `web/` tiene sus propias copias (`web/public/*.json`, `web/src/paginas/juego.ts`) y no los recibe solo.
- `docs/FRONTEND.md`: `web/` ya existe (PR #14) con su propia copia del juego; diferencias 12 (utensilios) y 13 (reparto de los niveles 1 y 2) con `shared/` y `levels/`.

## 2026-11-29 · Antigravity (Gemini) — PR 3 de `web/`: sala del profesorado (`profesor.html`) y repetición 3D de intentos

### Añadido / Cambiado
- `profesor.html` + `web/src/paginas/profesor.ts` + `web/src/api/profesor.ts`: panel del profesorado con el estilo de `prototipos/cocina-palabras/profesor.html` conectado a `GET /api/profesor/clase`, `GET /api/profesor/alumnos`, `GET /api/profesor/alumnos/{id}`, `PUT .../instrucciones` y `POST .../estudio` (mostrando recomendaciones como opciones para el profesor). Clases y niveles adaptados se mantienen marcados como `Datos de ejemplo`.
- `web/src/paginas/juego.ts`: soporte de repetición en la escena 3D (`?replay=1`) para reproducir cualquier intento guardado desde el detalle del alumno.

## 2026-11-29 · Antigravity (Gemini) — PR 2 de `web/`: el juego 3D (`index.html`), selector Auth0 en `login.html` y `alumno.html` completo

### Añadido / Cambiado
- `index.html` + `web/src/paginas/juego.ts`: escena 3D completa del prototipo (cocina, cocinero, nevera, sartén, ingredientes, charcos, comanda que se imprime/rompe, carteles de logros y Little JetMouse), sustituyendo la entrada de texto por el editor de bloques (`web/src/editor/bloques.ts`), animación de trazas con `ejecutarJson` (`cocina-shared`, mundos `tortilla` y `vaso`), validación con `POST /api/intentos` y pistas con `POST /api/pistas`.
- `login.html` + `web/src/paginas/login.ts`: recupera la tarjeta inicial «¿Cómo quieres entrar?» (estudiante / profesor) con estilo Auth0 antes de mostrar el formulario de entrar o registrarse.
- `alumno.html` + `web/src/paginas/alumno.ts`: recupera bienvenida, barra de progreso, notas del profesor y cosas a mejorar (marcadas como `Datos de ejemplo`), selector de color de avatar y controles completos de cuenta/ajustes.

## 2026-11-29 · Antigravity (Gemini) — PR 1 de `web/`: pantallas del prototipo (`intro`, `login`, `alumno`) conectadas al servidor

### Cambiado
- `web/` pasa a arquitectura multi-página de Vite reutilizando directamente el diseño y archivos de `prototipos/cocina-palabras/`: `intro.html`, `estilo.css`, `login.html` y `alumno.html`.
- `login.html` (`web/src/paginas/login.ts`): mantiene el estilo Auth0 del prototipo conectado a `POST /api/auth/login` y `POST /api/auth/registro` (ocultando la pestaña si `404` y marcando errores por campo); los botones rápidos de demo solo se muestran con `VITE_MOSTRAR_USUARIOS_DEMO=true` (documentado en `.env.example`).
- `alumno.html` (`web/src/paginas/alumno.ts`): mantiene rangos, prueba de nivel, cuenta y ajustes de idioma/tema del prototipo, alimentado con `GET /api/auth/yo` (inicial del avatar escapada con `escaparHtml`) y las 7 misiones reales de `GET /api/recetas`.

## 2026-11-29 · Antigravity (Gemini) — PR A de `web/`: base, login/registro, zona de alumnos y editor de bloques

### Añadido
- Proyecto `web/` (Vite + TypeScript + Three.js + `cocina-shared` local en `shared/build/dist/js/productionLibrary`), configurado en el puerto `5173`.
- Cliente HTTP (`web/src/api/cliente.ts`, `auth.ts`, `recetas.ts`) con token JWT en `sessionStorage`, redirección al login ante `401` y mensajes claros para `400`, `403`, `409`, `429` y `503`.
- Pantallas `intro.ts` (migrada de `prototipos/cocina-palabras/intro.html`) y `login.ts` (pestañas Entrar / Registrarse con ocultación automática si `404` y botones de acceso rápido para `ana`, `luis`, `sara` y `profe`).
- Zona de alumnos (`web/src/pantallas/alumno.ts`) conectada a `GET /api/recetas` y `GET /api/recetas/{id}` (5 misiones de la tortilla + 2 del vaso, sin nivel de variables ni datos ficticios).
- Editor de bloques sin texto libre (`web/src/editor/bloques.ts`) con arrastrar y soltar nativo HTML5, añadir/quitar/cambiar parámetros y soporte para bloques anidados (`repetir`, `repetir_hasta`, `si`, `aprender`, `usar_receta`) y acciones del mundo `vaso`.

## 2026-11-28 · Ivan + Claude Code — registro de alumnos y profesores (solo para la demo)

### Añadido
- `POST /api/auth/registro {usuario, nombre, contrasena, rol}`: crea un alumno o un profesor (sin código) y
  devuelve lo mismo que el login (201), para entrar directamente. Validación en `usuarios/ValidarRegistro.kt`
  (usuario 3–30 `[a-z0-9_]` en minúsculas, nombre 1–40, contraseña 8–72 bytes, rol); el 400 dice el `campo`.
  409 si el usuario ya existe (con cualquier mayúscula), 403 con el registro de profesores cerrado, 503 sin base de datos.
- Límite por IP en memoria (`auth/LimiteDeIntentos.kt`): 10 registros cada 15 minutos, 429 con `Retry-After`.
- Interruptores `REGISTRO_ACTIVO`, `REGISTRO_PROFESOR_ACTIVO` y `REGISTRO_LIMITE_POR_IP` en `Config` y
  `.env.example`; WARN al arrancar si el registro de profesores está abierto.
- Tests: `RegistroRoutesTest` (15) y la configuración del registro en `ConfigTest`.
- Docs: ruta y nota para la web en `docs/API.md` (y los códigos 409 y 429), `docs/USUARIOS_PRUEBA.md`,
  `server/requests.http` (sección "Registro") y decisión D15 en `docs/DECISIONES.md`.

### Cambiado
- `POST /api/auth/login` existe si `LOGIN_PRUEBA_ACTIVO` **o** `REGISTRO_ACTIVO` es `true` (antes, solo con el
  primero), para que los registrados puedan volver a entrar.
- Las 5 misiones de la tortilla copian la `explicacion` nueva del chef de `niveles.json` v2 (rama de Eidur), y el
  test que lo comprueba empareja por concepto: el prototipo tiene ahora una misión de variables que el servidor
  aún no tiene. Ese test fallaba desde la fusión con `main`.


## 2026-11-28 · Eidur + Claude Code — rama `feat/prototipo-zonas-y-guia`

### Añadido
- **Guía de integración del frontend** `docs/FRONTEND.md`: estado, archivos y pantallas del prototipo, el juego por dentro,
  datos que guarda el navegador, contratos (acciones, niveles, nodos ↔ bloques), diferencias con el simulador de
  `shared/`, **dónde va cada cosa**, lo que falta en el backend, el estado del sistema de profesores y un orden de trabajo.
- **Intro** `prototipos/cocina-palabras/intro.html`: «Hello World», 30 idiomas en 3 s (el catalán primero), «Cooking Code»
  fijo debajo, logo que se difumina y fundido hacia el login.
- **Login temporal** `login.html`: marca «Auth0» y botones de estudiante y profesor. Sin usuario ni contraseña.
- **Zona de alumnos** `alumno.html`: tres rangos (Pinche, Cocinero, Chef) en cajas 2D, prueba de nivel de 6 preguntas,
  continuar/repetir niveles, notas del profesor y cosas a mejorar (de ejemplo hasta tener API), cuenta y ajustes (tema,
  idioma es/ca/en, tamaño de texto, pistas, animaciones). El juego guarda progreso y errores en el navegador.
- **Sala del profesorado** `profesor.html` (datos de ejemplo, sin servidor): clases con seguimiento general al lateral;
  dentro de una clase, alumnos con nivel de 1 a 10 y el rendimiento de la clase al lado; dentro de un alumno, su
  rendimiento y un creador de niveles adaptados. **El sistema de profesores sigue sin implementarse en el backend.**
- `estilo.css`: estilo minimalista oscuro (degradado de JetBrains) con cajas planas en 2D, compartido por las dos zonas.

### Cambiado
- El prototipo se llama **Cooking Code** en los títulos, el README y el login.
- **Zona de alumnos y sala del profesorado más sobrias**, parecidas a las aplicaciones de estudio actuales: paleta corta
  (neutros, un azul de acento, verde y rojo solo para estados), sin degradados ni sombras, tipografía del sistema, tablas en
  lugar de tarjetas llamativas y menos adornos (sin gráficos de actividad, etiquetas ni colores de avatar). Los rangos siguen
  siendo cajas planas en 2D. Se quitan los ajustes de pistas automáticas, animaciones y color del avatar.
- **Estética JetBrains** en alumno y profesor: fondo #19191C, paneles #27282C, bordes #393B40, azul #3574F0, verde y rojo solo de estado; la marca va en JetBrains Mono.
- **La rata solo ayuda si se le pide** («Pedir pista» o «pista»); se quitan las pistas por inactividad y las que salían tras un error.
- **Sin versión móvil**: el juego es solo para PC; se quita todo el diseño adaptable a móvil.
- **Little JetMouse en un círculo** fijo arriba a la derecha, separado del chat: se ve su cabeza y el gorro asoma por arriba. **No habla sola**: tras dos órdenes con fallos ofrece una pista en un bocadillo (también se pide pulsándola o escribiendo «pista»). La presentación del nivel y las felicitaciones pasan a la conversación. El chat queda solo con la conversación, más ancho (760 px) y más bajo. Los carteles de logros cuelgan arriba a la izquierda.
- **Sin pizarra de variables**: se quita la pizarra 3D de la pared. Las variables funcionan igual y se ven en la conversación («Apuntado: pizcas = 2»); los textos del nivel 3, la acción, la prueba de nivel y los logros ya no hablan de pizarra.
- **`docs/FRONTEND.md` rehecha para unir con el backend**: estado con el registro de la fase 7, estructura de carpetas de `web/` propuesta, lista completa de cada función del prototipo con su destino (§11), mapa función → llamada al servidor y orden de llamadas al jugar una orden (§12), correspondencia de los 6 niveles con las 5 misiones, diferencia nueva de las pistas (la rata a los dos fallos ↔ `fallosEnEstaReceta` y `POST /api/pistas`) y orden de trabajo en 10 pasos con quién hace cada uno.
- README raíz: estructura con `prototipos/`, tabla «Estado actual» y enlace a `docs/FRONTEND.md`.

### Corregido
- Escribir «pista» ya da la pista del último problema (antes se borraba al leer la orden y salía la genérica).
- El botón «Guardar» bloqueado vuelve a avisar de que las funciones llegan en su nivel; ese aviso y el consejo de
  «Guardar» se habían quedado en silencio al pasar las pistas a «solo si se piden». La pista guardada se borra al reiniciar.
- «Cosas a mejorar» en `alumno.html`: el número salía suelto y el título iba pegado al texto; ahora título y explicación en dos líneas.

## 2026-11-28 · Ivan + Claude Code — misiones de la tortilla, parte B (recetas y servidor)

### Añadido
- **Cinco misiones** en `levels/tortilla_*.json`, una por nivel de `niveles.json` (título, `concepto` y textos
  del chef), cada una con un programa inicial con el error de su concepto y su solución.
- **`estructurasObligatorias`** en el objetivo: si la receta sale bien pero no se ejecuta la estructura de la
  misión → `objetivo_no_cumplido` con `estructurasQueFaltan` («…esta misión es para practicar los bucles: usa
  «repetir hasta»»). `repetir 3 { remover }` ya no vale en la misión de bucles.
- **Migración V6**: amplía el `CHECK` de `fallos.tipo_error` con los tipos nuevos y añade `fallos.bloque` ("6.1").
  El resumen de la clase y los agregados agrupan por bloque.
- Tutor: filtro anti-solución con las 16 acciones de la tortilla, pistas predefinidas por mundo, pistas que
  explican el concepto cuando falta una estructura, prompt con bloques numerados y bloque/vuelta del fallo.
- Datos de demo de la tortilla: los tres alumnos queman las patatas en el bloque 6.1 de la misión de bucles.
- `GET /api/recetas` devuelve `mundo`; el límite de 200 cuenta los bloques de dentro.

### Cambiado
- `Nivel` vale para los dos mundos (`vaso` / `tortilla`) y valida con `simular()`; `POST /api/intentos`
  devuelve la traza del mundo de la receta.
- Conceptos de los errores por lista de prioridad (`intentos/Conceptos.kt`).

## 2026-11-28 · Ivan + Claude Code — misiones de la tortilla, parte A (`shared/`)

### Añadido
- **Segundo mundo, "tortilla"**, en el simulador (`Cocina.kt`, `RecetaTortilla.kt`, `SimuladorTortilla.kt`),
  con los mismos nombres que `prototipos/cocina-palabras/acciones.json` para que la web anime la cocina 3D
  del prototipo sin traducir nada: 6 lugares, patatas, huevos, cuenco, aceite, dos platos, nevera, fuego,
  sartén, charcos y raciones servidas; las 16 acciones (`ir_a`, `coger`, `dejar`, `cortar`, `batir`,
  `encender_fuego`, `apagar_fuego`, `echar`, `remover`, `esperar`, `dar_la_vuelta`, `emplatar`, `servir`,
  `abrir`, `cerrar`, `limpiar`) con las reglas del cocinero literal, y las 7 condiciones.
- **Cocción por tics**: cada acción dura 1 tic, `esperar(s)` s tics y `remover` fríe uno más. Patatas doradas a
  los 6 tics y quemadas a los 12; la tortilla cuaja a los 4 y está lista por el otro lado a los 3; con 8 tics
  de más al fuego se quema. Los tiempos están en `Tiempos`.
- **Bloques con estructura** (`Bloques.kt`): `repetir`, `repetir_hasta`, `si`, `aprender` y `usar_receta`, con
  límites para que nada se cuelgue (`Limites`): `repetir` de 1 a 10 veces, `repetir_hasta` hasta 20 vueltas,
  5 recetas anidadas, receta que se usa a sí misma y 500 pasos como mucho → `bucle_sin_fin`.
- **Traza con ruta**: cada paso dice qué bloque es (`ruta`, p. ej. `[2, 0]`), en qué `vuelta` del bucle va,
  desde qué `usar_receta` se ha llamado (`llamada`) y, al comprobar una condición, su `resultado`. El error
  también lleva la `ruta`.
- **Errores nuevos**: `lugar_equivocado`, `manos_ocupadas`, `objeto_no_disponible`, `comida_quemada`,
  `tortilla_rota` y `bucle_sin_fin`, con mensajes cortos como los del prototipo, y sus pistas predefinidas
  en el tutor (hacían falta para que sus tests sigan en verde; se repasan en la parte B).
- `simular(recetaJson, programa)` y `contarBloques()` en `shared/` para el servidor.
- 53 tests nuevos (`SimuladorTortillaTest`), en JVM y JS, incluidas las cinco misiones resueltas con pocos bloques.

### Cambiado
- `ejecutarJson` elige el mundo según el campo `mundo` de la receta (`"tortilla"`; sin él, el del vaso).
  Su firma no cambia.
- `Traza` y `Paso` pasan a ser `TrazaDe<M>` y `PasoDe<M>` (con alias para los dos mundos). En el mundo del vaso
  el JSON es el mismo de antes, con `ruta` de más en los pasos y en el error.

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

## 2026-11-28 · Ivan + Claude Code — rama `feat/fase5-datos-demo`

La rama incluye la fase 4 (`feat/fase4-profesor` fusionada por Ivan en `61a834f`), que aún no está en `main`.

### Añadido
- **Receta `levels/medir_200ml.json`**: vaso de 300 ml y objetivo 200 ml. El programa inicial espera 5 s en vez
  de 4 y la cazuela acaba con 250 ml (`objetivo_no_cumplido`). Conceptos `["secuencia", "medir"]`.
- **Datos de demo** (`server/.../demo/`), solo con `LOGIN_PRUEBA_ACTIVO=true` y la variable nueva
  `DATOS_DEMO=true` (por defecto `false`): 19 intentos, 15 fallos y 6 pistas de ana, luis y sara repartidos en
  los últimos 4 días. Los tres fallan en el mismo paso de `verter_200ml` (paso 3, `vaso_derramado`); ana falla
  mucho por precondiciones y acaba resolviendo; luis va bien; sara se atasca en `medir_200ml`. Los programas
  pasan por el simulador (las trazas se pueden repetir); pistas predefinidas; sin Gemini ni estudios.
  - Idempotente: ids fijos (`UUID.nameUUIDFromBytes`); si el primer intento de la demo existe, no se carga.
  - El servidor la carga al arrancar si falta.
- **`./gradlew :server:recargarDemo`**: borra `pistas`, `fallos`, `intentos`, `estudios` e
  `instrucciones_profesor` (también las filas de pruebas de fases anteriores, como la instrucción de ana) y
  vuelve a cargar la demo con fechas de hoy. **Nunca borra usuarios.** Exige las dos variables a `true`.
- `docs/DEMO.md`: guion de la demo paso a paso, usuarios y cómo preparar los datos.
- `server/requests.http`: bloque «Demo en directo» con los pasos de sara en `medir_200ml`.
- 10 tests nuevos (`DatosDemoTest`): la historia, ids estables, carga idempotente, sin usuarios no carga, la
  limpieza borra pruebas anteriores pero no usuarios, y `/api/profesor/clase` con la demo (3 alumnos en el mismo
  paso). Más un test de `medir_200ml` en `RecetasTest` y de `DATOS_DEMO` en `ConfigTest`.
- Probado contra Tiger (DEV): la recarga borró las filas de prueba anteriores (2 intentos, 1 fallo, 3 pistas,
  1 estudio, 1 instrucción), cargó la demo y los 4 usuarios siguen igual (mismos ids y hashes). El servidor arrancó
  con «ya estaban cargados» y `GET /api/profesor/clase` muestra `vaso_derramado` en el paso 3 con 3 alumnos.

### Cambiado
- `conceptoDe`: en una receta con el concepto `medir`, `objetivo_no_cumplido` cuenta como `medir`.
- `Config`: `DATOS_DEMO` (y lectura común de las variables true/false).
- `ProfesorRoutesTest.unaClaseSinIntentosTieneLasRecetasACero`: ahora hay dos recetas.
- `.env.example`, `docs/ARQUITECTURA.md`, `docs/API.md`, `docs/USUARIOS_PRUEBA.md` y `README.md`.

## 2026-11-28 · Ivan + Claude Code — rama `feat/fase4-profesor`

La rama parte de `feat/fase3-tutor-gemini` (avance rápido a `95ac80b`), porque necesita las fases 2 y 3.

### Cambiado (revisión)
- Tiempo máximo de Gemini para el **estudio del profesor: 25 s** (antes 10 s). En la prueba real tardó
  8,3 s, demasiado cerca del límite. Las pistas del alumno siguen con 10 s. El cliente HTTP de Gemini
  admite hasta 25 s y cada uso pone su propio límite (`Application.kt`).

### Añadido
- **Panel del profesor** (solo rol profesor, con `soloProfesor`). La IA ayuda al profesor a decidir, no decide por él:
  - `GET /api/profesor/alumnos`: alumnos con nº de intentos, fallos, recetas resueltas, último intento e instrucción actual.
  - `GET /api/profesor/alumnos/{id}`: los 50 intentos más recientes con programa y traza (para repetir la
    animación), fallos, pistas, estudios y los datos agregados.
  - `PUT /api/profesor/alumnos/{id}/instrucciones`: guarda una instrucción para Gemini; desde ese momento las
    pistas del alumno la tienen en cuenta (vale la más reciente).
  - `POST /api/profesor/alumnos/{id}/estudio`: Gemini analiza solo datos agregados (por tipo de error, paso,
    concepto y receta; sin trazas ni el nombre del alumno) y devuelve `{resumen, dificultades, fortalezas,
    recomendaciones}`, con las recomendaciones como opciones. Si Gemini falla, tarda o responde mal, se calcula
    un estudio sin IA (`origen: "datos"`). 409 si el alumno no tiene intentos.
  - `GET /api/profesor/clase`: resumen sin IA; por receta, alumnos que la intentan y resuelven, y los 5 fallos
    (tipo y paso) con más alumnos distintos.
- **Migración V5** (`V5__estudios.sql`): tabla `estudios` (alumno, profesor, origen `gemini`/`datos`, resumen,
  dificultades, fortalezas y recomendaciones en jsonb, los datos usados y creado_en). Aplicada en Tiger (DEV).
- `profesor/RepositorioProfesor.kt` (Exposed), `profesor/Agregados.kt` (agregados por alumno y por clase, en
  Kotlin) y `profesor/Estudios.kt` (estudio con Gemini y estudio de respaldo con plantillas).
- `RepositorioUsuarios.listarAlumnos()`.
- 12 tests nuevos (`ProfesorRoutesTest`) con un Gemini falso y repositorios en memoria que comparten datos:
  permisos (alumno → 403, sin token → 401), lista, detalle con programa y traza, instrucción que llega al prompt
  de la pista, estudio con Gemini (solo agregados), estudio de respaldo si Gemini falla o responde mal, 409, 404
  y resumen de clase («3 alumnos fallan en el mismo paso»).
- `server/requests.http` y `docs/API.md`: los cinco endpoints con ejemplos (con `{{token_profe}}`).

### Cambiado
- `ClienteGemini.generar` recibe un `FormatoRespuesta` (`PISTA` o `ESTUDIO`), que elige el esquema JSON del SDK.
  La llamada con tiempo máximo y respaldo pasa a `generarConTiempoMaximo`, compartida por el tutor y los estudios.
- `Application.modulo` recibe también las dependencias del profesor (`DependenciasProfesor`).
- Tablas de Exposed: `instrucciones_profesor` con `id`, `profesor_id` y `creado_en`; `pistas` con `creado_en`.
- `docs/ARQUITECTURA.md`: tabla `estudios`, el estudio y el resumen de la clase, y los endpoints hechos.

## 2026-11-28 · Ivan + Claude Code — rama `feat/fase3-tutor-gemini`

La rama parte de `feat/fase2-recetas-intentos` (avance rápido a `6919f15`), porque necesita las recetas y los intentos.

### Añadido
- **Migración V4** (`V4__tutor.sql`): `instrucciones_profesor` (alumno, profesor, texto, creado_en; vale la más
  reciente y en esta fase solo se lee) y `pistas` (alumno, receta, intento, nivel 1–3, texto, concepto,
  origen `gemini`/`predefinida`, creado_en), hypertable sobre `creado_en`. Aplicada en Tiger (DEV).
- **Cliente de Gemini** (`tutor/ClienteGemini.kt`) con el SDK oficial `com.google.genai:google-genai` 2.6.0,
  detrás de la interfaz `ClienteGemini`: `GEMINI_API_KEY` y `GEMINI_MODEL`, respuesta JSON con `responseSchema`
  `{pista, concepto}` y 10 s de tiempo máximo.
- **Tutor** (`tutor/Tutor.kt`): nivel según los fallos (1–2 → 1, 3–4 → 2, 5+ → 3); prompt con título y objetivo,
  programa numerado, paso y mensaje del error, nivel e instrucciones del profesor; instrucción de sistema que
  prohíbe dar el programa corregido o la secuencia correcta (como mucho una instrucción en el nivel 3).
- **Filtro anti-solución** (`tutor/Filtro.kt`): descarta la pista si nombra 3 o más instrucciones (por nombre o
  por verbo en español), si está vacía o si pasa de 400 caracteres.
- **Pistas predefinidas** (`tutor/Predefinidas.kt`): 15 textos (5 tipos de error × 3 niveles) para cuando Gemini
  falla, tarda o su pista se descarta. La demo no se queda colgada.
- **`POST /api/pistas`** (solo alumnos): usa el último intento fallido del alumno en la receta (409 si no hay),
  guarda la pista y devuelve `{pista, nivel, concepto, origen}`.
- `RepositorioIntentos.ultimoFallido` y `RepositorioTutor` (instrucciones del profesor y pistas), con sus
  versiones en memoria para los tests.
- 23 tests nuevos (`TutorTest`, `PistasRoutesTest`) con un Gemini falso: niveles 1, 2 y 3, prompt con las
  instrucciones del profesor, pista con la solución descartada, Gemini que falla o tarda, respuestas que no son
  JSON, predefinidas que pasan el filtro, 409 sin fallos, 403 para el profesor, 404 y 400.
- `server/requests.http` y `docs/API.md`: `POST /api/pistas` con ejemplos.

### Cambiado
- `Application.modulo` recibe también las dependencias del tutor (`DependenciasTutor`).
- Dependencias nuevas: `google-genai` 2.6.0 y `exposed-java-time` (para ordenar por `creado_en`).
- `docs/ARQUITECTURA.md`: tablas `instrucciones_profesor` y `pistas`, y cómo funciona el tutor.

### Modelo de Gemini
- En la prueba real Gemini respondió **404 NOT_FOUND**: `gemini-2.5-flash` ya no está disponible para usuarios
  nuevos (Google sugiere `gemini-3.8-flash`). Se dio la pista predefinida, como estaba previsto.
- Probados a mano: `gemini-3.8-flash` y `gemini-3.7-flash` no respondían en 20 s y `gemini-3.5-flash` y
  `gemini-flash-latest` daban 503 por alta demanda; `gemini-3.1-flash-lite` respondía en ~1 s.
- Se cambia a **`gemini-3.1-flash-lite`** en el `.env`, `.env.example`, `docs/STACK.md`, el valor por
  defecto de `Config.kt` y su test. Prueba real: `POST /api/pistas` con ana → `"origen":"gemini"` en 2,6 s,
  con una pista de nivel 1 en forma de pregunta y sin la solución.

## 2026-11-28 · Ivan + Claude Code — rama `feat/fase2-recetas-intentos`

### Añadido
- **Receta `levels/verter_200ml.json`**: la receta (200 ml en la cazuela, vaso en la mesa, mano en
  reposo; conceptos `secuencia` y `precondiciones`), un `programaInicial` con un error (inclina el vaso
  antes de llevarlo a la cazuela → `vaso_derramado` en el paso 3) y la `solucion`, que nunca se envía a la web.
- **Catálogo de recetas** (`server/.../recetas/CatalogoRecetas.kt`): el servidor lee `levels/*.json` al
  arrancar (`NIVELES_DIR`, por defecto `levels`). No arranca si un archivo está mal o hay ids repetidos;
  avisa en el log si una solución no cumple su objetivo.
- **`GET /api/recetas`** y **`GET /api/recetas/{id}`** (con token): lista `{id, titulo, conceptos}` y
  receta + programa inicial, sin solución.
- **`POST /api/intentos`** (solo alumnos, nuevo `soloAlumno`): el servidor vuelve a ejecutar el programa con
  el simulador, guarda el intento y, si falla, el fallo con su concepto; devuelve
  `{intentoId, traza, exito, fallosEnEstaReceta}`. 400 si el programa no se entiende o pasa de 200 instrucciones.
- **Migración V3** (`V3__intentos_y_fallos.sql`): tablas `intentos` y `fallos`, hypertables de TimescaleDB
  sobre `creado_en` (clave primaria con `creado_en`) e índices por alumno y receta. Aplicada en Tiger (DEV).
- `RepositorioIntentos` (Exposed + `exposed-json` para `jsonb`) y su versión en memoria para los tests.
- 22 tests nuevos (`RecetasTest`, `RecetasEIntentosRoutesTest`): cada receta de `levels/` tiene una solución
  que cumple y un programa inicial que falla, carga del catálogo, rutas, roles, 400/404/503 y conteo de fallos.
- `server/requests.http`: listar recetas, ver una, intento que falla, intento correcto y 403 del profesor.
- `docs/API.md`: recetas e intentos con ejemplos y nota para la web (`ejecutarJson` para animar,
  `POST /api/intentos` para guardar y validar).

### Cambiado
- `Application.modulo` recibe también el catálogo de recetas y el repositorio de intentos; los tests usan
  `moduloDePrueba(...)`. `consultar { }` pasa a `routes/Consultar.kt` para usarlo en todas las rutas.
- `Config`: nueva opción `NIVELES_DIR` (también en `.env.example`).
- `docs/ARQUITECTURA.md`: tablas `intentos` y `fallos`, formato de `levels/*.json` y endpoints hechos.

### Quitado
- `levels/.gitkeep` (la carpeta ya tiene contenido).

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
