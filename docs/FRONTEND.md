# Frontend: guía de integración

> **Nota (2026-11-29):** la integración ya está hecha y el prototipo `prototipos/cocina-palabras/` se ha retirado del
> repositorio (sigue en el historial de git: `git show 3d105bf:prototipos/cocina-palabras/index.html`). El frontend
> es `web/`. Esta guía se conserva como referencia de cómo se pasó cada pieza.

## Pendiente en el front (funciones listas, falta la interfaz)

El servidor y las funciones de `web/` están hechos y probados; **faltan los botones y las pantallas**, que hace el
equipo web. Contrato completo de las rutas en [`API.md`](API.md).

**1. Misiones personales (sala del profesorado, ficha del alumno).** El profesor crea una misión solo para ese alumno
con la IA; sale como **borrador** (el alumno no la ve) hasta que la publica. Funciones en `web/src/api/profesor.ts`:

| Función | Para qué | Notas |
|---|---|---|
| `listarMisiones(alumnoId)` | Borradores y publicadas de ese alumno (las más nuevas primero) | `MisionPersonal[]` |
| `crearMisionDesdeEstudio(alumnoId)` | «Crear ejercicio sobre lo que falla» | Nunca falla por la IA: sin Gemini usa una plantilla (`origen: "plantilla"`) |
| `crearMision(alumnoId, descripcion)` | «Crear misión hablando con la IA»: qué verá el alumno, las indicaciones y qué tiene que hacer (10–2000 caracteres) | 503 sin Gemini, 422 si no sale una misión válida |
| `retocarMision(id, peticion)` | Pedir cambios a la IA sobre un borrador («más corta», «añade la sal») | 409 si ya está publicada |
| `publicarMision(id)` | El alumno pasa a verla | |
| `borrarMision(id)` | Descartar un borrador o retirar una publicada | |

Para la vista previa, cada `MisionPersonal` trae `receta` (con `chef.explicacion` y `subobjetivos`: `texto`, `ayuda`
de la comanda, `consejo` de la rata y `oculto`) y `solucion.instrucciones` (solo la ve el profesor). «Probar» es abrir
`index.html?receta=<id>` como profesor (puede abrir también los borradores). Tarda unos segundos: conviene un estado
de «la IA está creando la misión…».

**Alumno y juego.** `GET /api/recetas` ya devuelve las misiones publicadas del alumno con `personal: true`
(`RecetaResumen.personal`): falta enseñarlas aparte en su zona («Misiones para ti») y que no cuenten como Pinche. En el
juego tienen `rango: "personal"` y `nivel: 1`: hoy el ticket diría «MISIÓN 1/N»; conviene mostrar «MISIÓN PERSONAL» y
contar solo las de Pinche (`todasRecetas.filter((r) => !r.personal)`).

**2. Estudio del alumno en PDF.** `web/src/utils/estudioPdf.ts`:

```ts
import { guardarEstudioEnPdf } from '../utils/estudioPdf';
boton.addEventListener('click', () =>
  guardarEstudioEnPdf(det.estudios[0], det.alumno, { intentos, fallos, acierto, pistas: det.pistas.length }));
```

Imprime solo el estudio (A4, cabecera con la fecha, cifras, «Lo que falla», «Lo que hace bien», «Recomendación») y pone
de nombre de archivo `Estudio_<Nombre>_<AAAA-MM-DD>`; en el diálogo, «Guardar como PDF». También exporta
`htmlEstudio(…)` (para una vista previa) y `nombreArchivoEstudio(…)`.

**3. Estudio con el formato nuevo.** El servidor ya lo escribe así: `resumen` = **lo que falla** (con el nombre y el
patrón, «Ana falla al cortar la patata: siempre coge el cuchillo antes de dejarla…»), `dificultades` = otros fallos
(0–2), `fortalezas` = **lo que hace bien** (0–3) y `recomendaciones` = **una** recomendación. La ficha del alumno
todavía los enseña con los títulos antiguos («Resumen», «Dificultades», «Fortalezas»…): falta cambiarlos.

**4. Zona del alumno: «Revisar mis tareas» (sustituye «Cosas a mejorar · Datos de ejemplo»).** Un botón que llama a
`POST /api/alumno/repaso` (sin cuerpo, con el token del alumno) y enseña `resumen` («Cómo vas»), `loQueHacesBien`,
`loQueTeCuesta` y `consejo`. Tarda unos segundos (estado de carga). Errores con `{error}` en español para enseñarlo tal
cual: `409` si aún no ha jugado, `429` si lo pide otra vez antes de 30 s. Después, un botón «Descargar en PDF» que hace
`GET /api/alumno/repaso/pdf` con el token y descarga el archivo (`Repaso_Ana_2026-11-29.pdf`); el código está en
[`API.md`](API.md#get-apialumnorepasopdf--descargar-mi-último-repaso-en-pdf--solo-alumnos). `404` si aún no ha pedido
el repaso. El repaso no se guarda: al recargar la página hay que pedirlo otra vez.

Esta guía describe **todo el frontend que existe hoy** (el prototipo `prototipos/cocina-palabras/`), lo que ya
hace el backend y **dónde va exactamente cada pieza** cuando se unan. Está escrita para que una persona o una IA
pueda tocar una parte sin leer todo el código. Si algo del prototipo no aparece en la §11 (lista completa), es un
fallo de esta guía: añádelo.

> **Resumen en cinco frases.** El frontend de hoy es un prototipo estático (HTML + CSS + JavaScript, Three.js
> desde CDN) con cinco pantallas: intro, login temporal, zona de alumnos, sala del profesorado y el juego de la
> cocina. Ya existe un primer `web/` (Vite + TypeScript, PR #14 del equipo web), hecho a partir de una versión anterior del prototipo. El servidor de Ivan ya tiene el simulador de la tortilla
> (`shared/`), 5 misiones (`levels/tortilla_*.json`), login, **registro abierto para la demo**, intentos, pistas con
> Gemini y un panel del profesor básico. Hoy el prototipo **no habla con el servidor**: guarda todo en el navegador
> y decide él mismo si algo sale bien. Unirlos es: mover las piezas a `web/`, cambiar `localStorage` por la API y
> dejar que **el simulador de `shared/` decida** (el JavaScript del juego pasa a ser solo animación).

## Índice

1. [Cómo usar esta guía](#1-cómo-usar-esta-guía)
2. [Estado actual](#2-estado-actual)
3. [Archivos del prototipo](#3-archivos-del-prototipo)
4. [Flujo de pantallas](#4-flujo-de-pantallas)
5. [Las pantallas una a una](#5-las-pantallas-una-a-una)
6. [El juego por dentro](#6-el-juego-por-dentro)
7. [Datos que guarda el navegador](#7-datos-que-guarda-el-navegador)
8. [Contratos: acciones, niveles y programas](#8-contratos-acciones-niveles-y-programas)
9. [Diferencias entre el prototipo y el simulador de `shared/`](#9-diferencias-entre-el-prototipo-y-el-simulador-de-shared)
10. [Dónde va cada cosa (carpetas de `web/`)](#10-dónde-va-cada-cosa-carpetas-de-web)
11. [Lista completa: cada función del prototipo y su destino](#11-lista-completa-cada-función-del-prototipo-y-su-destino)
12. [Mapa de conexiones: función del prototipo → llamada al servidor](#12-mapa-de-conexiones-función-del-prototipo--llamada-al-servidor)
13. [Backend: lo que hay y lo que falta](#13-backend-lo-que-hay-y-lo-que-falta)
14. [Sistema de profesores](#14-sistema-de-profesores)
15. [Orden de trabajo](#15-orden-de-trabajo)
16. [Reglas del proyecto](#16-reglas-del-proyecto)
17. [Cómo ejecutar el prototipo](#17-cómo-ejecutar-el-prototipo)

---

## 1. Cómo usar esta guía

Antes de cambiar nada, lee en este orden: `README.md`, esta guía, [`ARQUITECTURA.md`](ARQUITECTURA.md),
[`API.md`](API.md) y [`DECISIONES.md`](DECISIONES.md) (la D11 define el frontend). Después, busca tu tarea:

| Si te piden… | Mira | Toca |
|---|---|---|
| Cambiar cómo se ve la zona de alumnos o la del profesor | §3, §5 | `prototipos/cocina-palabras/estilo.css` y la página |
| Añadir una acción o un truco que el cocinero entiende | §8.1, §6 | `acciones.json` **y** `index.html` (`HANDLERS`) |
| Cambiar un nivel, sus pasos o sus textos | §8.2 | `niveles.json` (y `levels/tortilla_*.json` en el servidor) |
| Cambiar una regla de la cocina (qué falla y cuándo) | §9 | **`shared/` (Kotlin)**, no el JavaScript del prototipo |
| Conectar una pantalla al servidor | §12, §13 | `web/src/api/` + la pantalla |
| Guardar algo que hoy está en `localStorage` | §7, §13.3 | tabla nueva + endpoint |
| Algo del profesorado | §14 | casi todo falta en el backend |
| Hablar con Gemini | §13.4 | solo el servidor: **nunca** una clave en la web |
| Saber si algo se ha quedado sin destino | §11 | — |

Reglas que no se discuten (detalle en §16): el **simulador decide** si algo sale bien (Gemini nunca); ninguna
clave en el navegador; todo en español; los cambios se documentan en `CHANGELOG.md`.

## 2. Estado actual

| Parte | Estado |
|---|---|
| Intro, login temporal, zona de alumnos, sala del profesorado, juego | ✅ Prototipo estático en `prototipos/cocina-palabras/` |
| `web/` (Vite + TypeScript + Three.js) | ⚠️ Existe desde el PR #14 (equipo web): intro, login/registro, alumno y juego con `ejecutarJson` y editor de bloques. Tiene **sus propias copias** (`web/public/acciones.json`, `niveles.json`, `web/src/paginas/juego.ts`) de una versión anterior del prototipo: no incluye utensilios ni las partes del nivel 1 (la rata en círculo con ayuda tras dos fallos sí, desde la rama `feat/web-rata`). La estructura de carpetas real difiere de la propuesta de §10 |
| Conexión del frontend con el servidor | ❌ Ninguna: todo va a `localStorage`/`sessionStorage` |
| Login con usuario y contraseña | ✅ Servidor (`POST /api/auth/login`); ❌ el prototipo no lo usa |
| Registro abierto (solo demo, decisión D15) | ✅ Servidor (`POST /api/auth/registro`); ❌ el prototipo no tiene pantalla |
| Auth0 | ❌ El login del prototipo es de mentira (dos botones con la marca «Auth0») |
| Simulador de la tortilla, 5 misiones, intentos, pistas Gemini | ✅ Servidor y `shared/` (Ivan) |
| Interpretar texto con Gemini (chat → bloques) | ❌ Hoy lo hace un intérprete local en JavaScript |
| Zona de alumnos con datos reales (progreso, mejoras, notas) | ❌ Datos y notas de ejemplo |
| **Sistema de profesores** (clases, relación profesor–alumno, niveles adaptados) | ⚠️ **No implementado**: ver §14 |

**Datos de ejemplo.** La sala del profesorado (3 clases, 18 alumnos) y las «notas del profesor» de la zona de
alumnos son inventadas. Las dos páginas lo avisan con una etiqueta.

## 3. Archivos del prototipo

Todo está en `prototipos/cocina-palabras/` (sin compilar; se sirve como archivos estáticos).

| Archivo | Líneas | Qué es |
|---|---|---|
| `intro.html` | ~160 | Intro animada: «Hello World», 30 idiomas, logo JetBrains y fundido |
| `login.html` | ~120 | Login temporal con la marca «Auth0» y dos botones (estudiante / profesor) |
| `alumno.html` | ~490 | Zona de alumnos: rangos, prueba de nivel, continuar/repetir, notas, mejoras, cuenta y ajustes |
| `profesor.html` | ~270 | Sala del profesorado: clases, seguimiento general, alumnos con nivel 1–10, niveles adaptados |
| `index.html` | ~2370 | **El juego**: cocina 3D, chat, ticket, Little JetMouse, logros. Un solo archivo |
| `estilo.css` | ~100 | Estilo compartido por `alumno.html` y `profesor.html` (paleta JetBrains, ver abajo) |
| `acciones.json` | — | Catálogo de lo que entiende el cocinero: 31 acciones, vocabulario, 7 condiciones, estructuras, 24 trucos |
| `niveles.json` | — | Los 6 niveles: pasos, reto, textos del chef |
| `cuarto.html` | ~860 | Primera prueba (una habitación con un personaje). **No forma parte del producto**: no se migra |
| `README.md`, `HISTORIAL.md` | — | Qué es el prototipo, y qué se pidió y se hizo en cada vuelta |

Cada página lleva su JavaScript dentro del propio HTML.

**Estética.**
- **Alumno y profesor** (`estilo.css`): sobria, para estudiar, paleta de JetBrains y **sin degradados ni sombras**.
  Oscuro: `--fondo #19191C`, `--panel #27282C`, `--relleno #2B2D30`, `--borde #393B40`, `--texto #DFE1E5`,
  `--suave #868A91`; acento `--acento #3574F0`; estados `--ok #5FB865`, `--error #F75464`. Claro: `#F7F8FA`,
  `#FFFFFF`, `#EBECF0`, texto `#27282E`. Tipografía del sistema; la marca en JetBrains Mono. Tablas en vez de
  tarjetas llamativas. Los tres rangos son cajas planas en 2D.
- **Juego** (`index.html`): estilo propio (cocina 2.5D, ticket de restaurante, chat de cristal translúcido).
  Tipografías Courier Prime, JetBrains Mono y Rye (Google Fonts). Three.js r128 desde cdnjs. **Solo para PC**:
  no hay diseño para móvil.
- **Intro**: JetBrains Mono. **Login**: Inter.

## 4. Flujo de pantallas

```
intro.html ──(fundido, ~9 s o «Saltar»)──► login.html ──┬─ «Entrar como estudiante» ─► alumno.html ──► index.html
                                                         └─ «Entrar como profesor»  ─► profesor.html

alumno.html ──► index.html              (primera vez / «Empezar a cocinar»)
alumno.html ──► index.html?continuar=1  (sigue en el último nivel, desde su principio)
alumno.html ──► index.html?nivel=N      («Repetir» el nivel N; solo si ya lo empezó: necesita su foto en cooking.niveles)
index.html  ──► alumno.html             (botón «Ir a mi zona» al terminar)
profesor.html: #/                              clases
               #/clase/{claseId}               una clase
               #/alumno/{claseId}/{alumnoId}   un alumno
```

`login.html` guarda el papel elegido en `sessionStorage` (`cocina.rol`). Hoy ninguna página lo comprueba:
**cualquiera puede abrir cualquier URL**. Con el login real, cada pantalla debe exigir token y rol (§13.2).

## 5. Las pantallas una a una

### 5.1 `intro.html`
Muestra «Hello World» 2 s, después el saludo en 30 idiomas en 3 s (catalán primero) con «Cooking Code» fijo
debajo, el logo de JetBrains que se difumina y un fundido hacia el color de la siguiente pantalla
(constantes `SIGUIENTE` y `COLOR_SIGUIENTE`). Se salta con botón, clic, Intro o Escape. **No depende del
backend.**

### 5.2 `login.html`
Dos botones. `DESTINOS = { estudiante: 'alumno.html', profesor: 'profesor.html' }`. **Se sustituye** por el login
real con dos pestañas:
- **Entrar**: usuario + contraseña → `POST /api/auth/login` → `{token, caducaEn, usuario}`.
- **Registrarse** (solo demo): usuario, nombre visible, contraseña (mínimo 8) y rol → `POST /api/auth/registro`.
  Con 201 se entra directamente; con 400 se marca el campo que dice `campo`; con 403 solo se deja elegir «alumno»;
  con 404 se oculta la pestaña (registro cerrado); 409 y 429 muestran `error`. Detalle y ejemplo en `API.md`.

En los dos casos: token en `sessionStorage` y redirección según `usuario.rol` (`alumno` → zona de alumnos,
`profesor` → sala del profesorado). Auth0 llegará después y sustituirá a las dos pestañas.

### 5.3 `alumno.html` (zona de alumnos)
- **Primera vez** (`cooking.alumno.visitado` falso): bienvenida, tres rangos en cajas 2D (Pinche/Básico,
  Cocinero/Aprendiz, Chef/Moderado; solo el primero abierto) y el botón «Hacer prueba de nivel».
- **Prueba de nivel**: 6 preguntas de lógica literal (`PRUEBA`, en es/ca/en). 4–5 aciertos desbloquean Cocinero;
  6, también Chef. Terminar el nivel 6 del juego desbloquea Cocinero.
- **Vez siguiente**: saludo, «Continuar» con barra de progreso, lista de ejercicios con «Repetir», **notas del
  profesor** (de ejemplo), **cosas a mejorar** (calculadas en local a partir de `cooking.errores`, como título y
  explicación; el sitio de Gemini está marcado «sin conectar») y el panel **Mi cuenta** (información personal y
  configuración).
- **Ajustes**: tema oscuro/claro/sistema, idioma (es, ca, en: toda la interfaz), tamaño de texto, cerrar sesión
  y borrar progreso.
- Solo el rango Pinche tiene contenido; entrar en Cocinero o Chef dice «en preparación».

Funciones principales: `pintar()` (repinta todo), `pintarCubos()` (rangos), `pintarTablero()` (continuar y
ejercicios), `pintarMejoras()`, `abrirPrueba()` / `resultadoPrueba()`, `abrirCuenta()`, `ajustar()`,
`elegirRango()`. Textos en tres idiomas en `TXT`; la función `t(clave)` los lee.

### 5.4 `profesor.html` (sala del profesorado)
Ver §14. Tres vistas por `location.hash`: lista de clases, una clase (alumnos con **nivel 1–10** y al lado el
**rendimiento de la clase**) y un alumno (rendimiento + **creador de niveles adaptados** con «Sugerir según sus
errores»). Al lateral, siempre visible, el **seguimiento general** de todas las clases, quién **necesita atención**
y los **errores más comunes**. Funciones: `vistaClases()`, `vistaClase()`, `vistaAlumno()`, `pintarGeneral()`,
`stats()`, `nivelDe()`, `sugerencia()`.

### 5.5 `index.html` (el juego)
Escena 3D de una cocina en vista lateral (cámara ortográfica) con un cocinero que obedece órdenes escritas.
Elementos de pantalla:
- **Ticket** de comanda arriba en el centro: pasos del nivel, se imprime a tirones y se rompe («ROMPER» /
  «IMPRIMIR COMANDA»).
- **Chat** abajo a la derecha, ancho (760 px) y bajo: solo la conversación, el campo de órdenes, **Deshacer**,
  **Decir**, contador de órdenes y reloj. Se arrastra y se minimiza. Encima del campo, una **franja de ayuda** con la
  parte del nivel (§8.2).
- **Little JetMouse**: un **círculo fijo arriba a la derecha** con su cabeza (el gorro asoma por arriba; el círculo no se mueve al salir el texto) y un
  bocadillo a su izquierda.
- **Carteles de logros** colgados con cadenas, arriba a la izquierda.
- **Bocadillo del cocinero** y **medidor de cocción** sobre la escena (siguen a su objeto).
- **Pantalla de desastre** (reiniciar el nivel o deshacer) y **pantalla de victoria**.
- **Guardar** junto a cada orden que sale bien (receta reutilizable, con candado hasta el nivel de funciones) y
  **Mis recetas** con sus botones.

**La rata no habla sola.** `chefSay()` guarda en silencio las ayudas (tipo `hint`) en `G.pista` y cuenta **un
fallo por orden** (`G.fallos`, `G.falloEnOrden`). A los **dos fallos** (`FALLOS_PARA_AYUDA`) ofrece una pista en su
bocadillo («Sí, dame una pista» / «No, gracias»). Pulsar la rata o escribir «pista» la pide en cualquier momento
(`pedirAyuda()`, que usa la pista del último problema y si no, `hintText()`). El contador vuelve a cero tras cada
oferta, cada pista y cada subida de nivel. La presentación del nivel, las felicitaciones y los avisos de «Guardar»
van a la **conversación** (`log(…, 'bot')`).

**Pasos mínimos con utensilios.** Solo hay una mano: para coger algo hay que soltar lo que se lleva. Cortar pide
**las patatas en la encimera y el cuchillo en la mano**; batir, **huevos y cuenco en la encimera y el batidor en la
mano**; remover y dar la vuelta, **la espátula en la mano** (dar la vuelta ya no usa un plato). Ejemplo del nivel 1:
«ve a la despensa», «coge las patatas», «ve a la encimera», «deja las patatas en la encimera», «coge el cuchillo»,
«corta las patatas», «deja el cuchillo en la encimera». El intérprete acepta muchas formas de decir cada orden
(«ves a reserva», «coje», «agarra», «suelta», «pon», «trocea», «mezcla»…; lista en `acciones.json`). Soltar sin decir
dónde sigue dejándolo en el suelo (cocinero literal).

**Variables** (desde el nivel 3): «pizcas = 2» se guarda en `G.vars` y se anuncia en la conversación
(«Apuntado: pizcas = 2.»). Ya **no hay pizarra** en la pared.

## 6. El juego por dentro

`index.html` es un solo archivo. Se lee de arriba abajo en estas secciones (marcadas con comentarios
`/* ====== … ====== */`):

| Sección | Qué hay | Funciones/objetos clave |
|---|---|---|
| Datos | Carga `acciones.json` y `niveles.json` al arrancar | `ACCIONES`, `NIVELES`, `STEPS`, `prepararDatos()` |
| Three.js | Escena, cámara ortográfica, texturas dibujadas en canvas, muebles, nevera, fogón | `resize()`, `canvasTex()`, `STATIONS` |
| Objetos | Patatas, huevos, cuenco, aceite, sal, dos platos y **utensilios**: cuchillo y batidor (encimera), espátula (fogón) | `makeItem()`, `I`, `place()`, `needTool()` |
| Personaje | Cocinero con brazos, piernas, cabeza y gorro | `hero`, `hand` |
| Estado | Posición, fuego, sartén, nivel, recetas, variables, pista guardada, fallos | `P`, `G`, `PAN` |
| Bocadillo y registro | Bocadillo del cocinero, conversación, errores para «Cosas a mejorar» | `say()`, `log()`, `registrarError()` |
| Acciones | Cada orden como una **tarea** que comprueba dónde está el cocinero | `HANDLERS`, `task()`, `cerca()`, `estaAqui()`, `aquiNo()`, `grabTask()`, `dropTask()`, `cutTask()`, `beatTask()`, `fireTask()`, `pourResolve()`, `stirTask()`, `flipTask()`, `plateTask()`, `serveResolve()`, `fridgeTask()`, `cleanTask()`, `derramar()` |
| Cocción | El tiempo real pasa: patatas, cuajado, quemado | `cook(dt)`, `meterInfo()` |
| Intérprete | Texto en español → programa (nodos) → tareas | `interpretar()`, `interpretarLocal()`, `parseClause()`, `matchAction()`, `parseVariable()`, `compileNode()`, `evalCond()`, `untilTask()`, `command()` |
| Niveles | Pasos, retos, bloqueo de lo que toca después | `levelData()`, `checkLevel()`, `levelUp()`, `bloqueado()`, `hintText()` |
| Little JetMouse | Círculo, bocadillo, cuenta de fallos y pistas bajo petición | `chefSay()`, `ofrecerAyuda()`, `pedirAyuda()`, `mostrarBocadillo()`, `cerrarBocadillo()`, `chefIntro()` |
| Partida | Ganar, reiniciar, desastre | `win()`, `reset()`, `fail()` |
| Logros | Carteles de madera | `award()` |
| Bucle | Animación por fotograma | `frame()` |
| UI | Ticket que se imprime/rompe, chat que se mueve y minimiza | `setTicketOpen()`, `moveChat()`, `setChatMin()` |
| Recetas guardadas | «Guardar», «Mis recetas» (candado hasta el nivel 6) | `offerSave()`, `saveRecipe()`, `renderRecipes()` |
| Deshacer | Foto del estado antes de cada orden | `snapshot()`, `undo()`, `restoreState()` |
| Trucos | 24 animaciones graciosas | `TRUCOS_ANIM`, `trickTask()` |
| Progreso | Datos para la zona de alumnos | `guardarProgreso()`, `registrarError()` |

**El intérprete** es el punto de unión más importante con el backend. Convierte el texto en una lista de
**nodos**; hoy lo hace `interpretarLocal()` con las palabras de `acciones.json`. La función
`interpretar(texto)` es **el sitio** donde se enchufará Gemini: debe devolver los mismos nodos (§8.3).

**Cocinero literal.** El cocinero solo actúa donde está y con lo que se le dice: sin «ve a…» no se mueve;
«echa el aceite» sin «en la sartén» lo tira al suelo; «bate los huevos» sin «en el cuenco» los pierde;
«deja el plato» sin «en la mesa» lo deja en el suelo. Algunos errores son **desastres** (pantalla de fallo con
«Reiniciar el nivel»): huevos perdidos, sal sin cantidad o de más, plato con ración en el suelo, tortilla quemada.

**Niveles del juego** (6): Secuencia, Programa, Variables, Bucles, Condiciones, Funciones (`niveles.json`).

## 7. Datos que guarda el navegador

Hoy todo vive en `localStorage` (y un dato en `sessionStorage`). Es **lo que el backend tiene que sustituir**.

| Clave | Quién escribe | Quién lee | Forma | Equivalente en el servidor |
|---|---|---|---|---|
| `cooking.alumno` | `alumno.html` | `alumno.html` | `{visitado, desbloqueado (1–3), nombre, usuario, clase, profesor, alta}` | Perfil y rango del alumno (§13.3) |
| `cooking.ajustes` | `alumno.html` | `alumno.html` | `{tema, idioma, texto}` | Ajustes del usuario (§13.3) |
| `cooking.progreso` | `index.html` | `alumno.html`, `index.html` | `{nivel, maxNivel, completado}` | **Derivable de `intentos`** (misiones resueltas) |
| `cooking.errores` | `index.html` | `alumno.html` | `{destino, sitio, manos, vocabulario, detalle, fallos:[{nivel, motivo}]}` | **Derivable de `fallos`** (tipos de error del simulador) |
| `cooking.niveles` | `index.html` | `index.html`, `alumno.html` | foto del estado al empezar cada nivel | **Solo cliente** (para «Reiniciar» y «Repetir») |
| `cooking.nivelesAdaptados` | `profesor.html` | `profesor.html` | `{alumnoId: [{id, titulo, concepto, dificultad, objetivo, pista, sinPistas, limite, creado}]}` | Tabla de niveles adaptados (§13.3) |
| `cocina.recetas` | `index.html` | `index.html`, `alumno.html` | `{nombre: textoDeLaOrden}` | Recetas guardadas del alumno, como **bloques** (§13.3) |
| `cocina.trucos` | `index.html` | `index.html`, `alumno.html` | `["voltereta", …]` | Opcional (logros) |
| `cocina.chat`, `cocina.chatMin`, `cocina.ticketOpen` | `index.html` | `index.html` | posición y estado de la interfaz | **Solo cliente** |
| `sessionStorage` `cocina.rol` | `login.html` | nadie | `"estudiante"` / `"profesor"` | Sustituido por el token JWT y `usuario.rol` |

Las claves `cooking.*` las comparten varias pantallas; las `cocina.*` son del propio juego. Las variables del
alumno (`G.vars`) **no se guardan**: viven solo durante la partida.

## 8. Contratos: acciones, niveles y programas

### 8.1 `acciones.json`
Es el catálogo de lo que sabe hacer el cocinero y **la base para conectar Gemini**: cada acción tiene `nombre`,
`descripcion` y `parametros` en formato de *function declaration*.

| Clave | Contenido |
|---|---|
| `vocabulario` | `objetos`, `lugares`, `direcciones`, `numeros`, `separadores` (palabras clave del intérprete local) |
| `estructuras` | `repetir`, `repetir_hasta`, `si`, `aprender`, `usar_receta`, `variable` |
| `condiciones` | `manos_vacias`, `patatas_doradas`, `tortilla_cuajada`, `tortilla_lista`, `fuego_encendido`, `fuego_apagado`, `tengo_objeto` |
| `acciones` (31) | Ver abajo |
| `trucos` (24) | `{id, nombre, palabras[]}`: animaciones graciosas. Solo cliente |

Los campos `local_*` (`local_patrones`, `local_palabras`) y `inmediata` **solo los usa el intérprete local**;
Gemini los ignora.

Acciones por tipo, para saber **cuáles viajan al servidor**:

| Tipo | Acciones | ¿Va al simulador? |
|---|---|---|
| Cocina | `ir_a`, `coger`, `dejar`, `cortar`, `batir`, `echar`, `remover`, `esperar`, `encender_fuego`, `apagar_fuego`, `dar_la_vuelta`, `emplatar`, `servir`, `abrir`, `cerrar`, `limpiar` | **Sí** (son las de `shared/`) |
| Movimiento libre | `mover`, `retroceder`, `volver`, `mirar`, `girarse` | No: solo animación/orientación |
| Diversión | `bailar`, `saludar`, `saltar`, `truco` (24 trucos) | No: solo cliente |
| Interfaz | `deshacer`, `romper_comanda`, `imprimir_comanda`, `ayuda`, `reiniciar`, `pedir_pista` | No: solo cliente (`pedir_pista` llama a `POST /api/pistas`, §12) |

### 8.2 `niveles.json`
`{version, receta, chef:{nombre, saludo, no_entiendo, bloqueado, inactivo, final}, niveles:[…]}`. Cada nivel:
`{id, concepto, titulo, explicacion, analogia, pasos:[{id, t, h, pista?}], partes?:[…], reto:{tipo, texto, ejemplo}, fin}`.
El `reto.tipo` puede ser `ninguno`, `frase`, `variable`, `bucle`, `condicion` o `funcion`.

- `h` es lo que enseña el ticket; `pista` (opcional) son las órdenes completas que da la rata si se le pide.
- **`partes`** (hoy solo el nivel 1): `{nombre, ayuda, pasos:[ids], texto}`. La franja del chat muestra la primera parte
  con pasos sin hacer, y cada parte ayuda menos que la anterior. Nivel 1: **Patatas** (qué hacer: todas las órdenes),
  **Huevos** (dónde ir: solo los sitios) y **Cocción** (solo el objetivo: fuego encendido y aceite en la sartén).
- Nivel 2 (Programa) es ahora **llevar la sal al fogón en una sola orden**; el nivel 3 solo la echa con la variable.

- `chef.saludo` y `chef.inactivo` **ya no se usan** (la rata no habla sola y no hay avisos por inactividad).
  `analogia` tampoco se muestra ya en el juego. Se conservan porque los textos están copiados en `levels/`.
- Los textos del chef son los que Ivan copió en `levels/tortilla_*.json` (`chef.explicacion`, `analogia`, `fin`).

**Correspondencia de niveles** (prototipo → misión del servidor):

| Nivel del prototipo | Concepto | Receta del servidor |
|---|---|---|
| 1 | Secuencia (patatas, huevos, cocción) | `tortilla_1_secuencia` + el fuego y el aceite de `tortilla_2_programa` (§9, diferencia 13) |
| 2 | Programa (sal junto al fogón) | `tortilla_2_programa` (otro contenido) |
| 3 | Variables | **ninguna** (ver §9, diferencia 1) |
| 4 | Bucles | `tortilla_3_bucles` |
| 5 | Condiciones | `tortilla_4_condiciones` |
| 6 | Funciones | `tortilla_5_funciones` |

### 8.3 El programa del jugador: nodos del prototipo ↔ bloques de `shared/`

El intérprete produce **nodos**; el simulador de `shared/` consume **bloques** dentro de
`{"instrucciones": [...]}` (formato en [`ARQUITECTURA.md`](ARQUITECTURA.md#bloques-con-estructura-mundo-tortilla)).
Son casi lo mismo, con estas traducciones:

| Nodo del prototipo | Bloque de `shared/` | Nota |
|---|---|---|
| `{tipo:'accion', nombre, args:{objeto, lugar, segundos}}` | `{nombre, objeto, lugar, segundos}` | Los `args` pasan a campos del propio bloque |
| `{tipo:'repetir', veces, cuerpo}` | `{nombre:'repetir', veces, cuerpo}` | `cuerpo` son bloques |
| `{tipo:'hasta', condicion, negada, objeto, cuerpo}` | `{nombre:'repetir_hasta', condicion, negada, objeto, cuerpo}` | |
| `{tipo:'si', condicion, negada, objeto, cuerpo}` | `{nombre:'si', …}` | |
| `{tipo:'aprender', nombre, cuerpo:'texto'}` | `{nombre:'aprender', receta, cuerpo:[bloques]}` | ⚠️ El prototipo guarda el **texto** y lo vuelve a interpretar; `shared/` necesita los **bloques** |
| `{tipo:'llamar', nombre}` | `{nombre:'usar_receta', receta}` | |
| `{tipo:'variable', nombre, valor}` | *(no existe)* | ⚠️ Ver §9, diferencia 1 |
| `{tipo:'desconocido', texto}` | *(no se envía)* | El cliente lo muestra como «No entiendo» y cuenta como fallo para la rata |

Objetos: el prototipo dice `plato` (el que toque) y `sal`; `shared/` distingue `plato` y `plato2` y no tiene `sal`.
El prototipo tiene además `cuchillo`, `batidor` y `espatula`, que `shared/` no tiene (§9, diferencia 12). `dejar` lleva
`objeto` opcional: «deja el cuenco» con la espátula en la mano no suelta nada.

## 9. Diferencias entre el prototipo y el simulador de `shared/`

El prototipo **decide él mismo** si algo sale bien y `shared/` también (con las mismas palabras, pero no con
las mismas reglas). Antes de conectar hay que resolver estas diferencias con Ivan. **La regla del proyecto manda:
gana `shared/`; el JavaScript del prototipo pasa a ser solo animación.**

| # | Tema | Prototipo | `shared/` (Ivan) | Qué hacer |
|---|---|---|---|---|
| 1 | Variables y sal | Nivel 3, `sal`, `cantidad`, errores de sal | No existen (5 misiones, sin nivel de variables) | Decidir: añadirlos a `shared/` (bloque `variable`, objeto `sal`, misión nueva) o sacarlos del juego |
| 2 | Qué pasa tras un error | Los avisos no paran el programa; solo los «desastres» | **Se para en el primer error** | Usar la parada de `shared/` |
| 3 | «Sin decir dónde» | `echar` con `lugar` opcional: sin «en la sartén» cae al suelo | `echar` no tiene destino: en el fogón cae en la sartén, fuera cae al suelo | Decidir si `echar` (y `batir`, `dejar`) ganan `lugar`; si no, traducirlo en la capa del intérprete |
| 4 | Tiempo | Segundos reales (patatas 7 s, cuajado 5 s, quemado ~34 s) | **Tics** (patatas 6, quemadas a 12; cuaja a 4; vuelta 3; quemada +8) | La web anima una traza: duración de un tic = constante en la animación |
| 5 | Recetas guardadas | Texto de la orden | Bloques dentro de `aprender` | Guardar bloques (§8.3) |
| 6 | Niveles | 6 | 5 misiones | Sumar la de variables o fusionar (tabla de §8.2) |
| 7 | Errores | Avisos con texto propio | Tipos: `lugar_equivocado`, `manos_ocupadas`, `objeto_no_disponible`, `comida_quemada`, `tortilla_rota`, `bucle_sin_fin`… | Mostrar el `mensaje` del error de la traza; `registrarError()` deja de existir |
| 8 | Chef | «Little JetMouse» | «Little JetMouse» (ya renombrado en `API.md` y `levels/`) | ✅ Resuelto |
| 9 | Estructuras obligatorias | El reto del nivel se comprueba en el cliente | `estructurasObligatorias` en el objetivo | Usar la del servidor (`estructurasQueFaltan` en el error) |
| 10 | Deshacer, Reiniciar nivel, desastres | Foto del estado en el cliente | No existen (el estado vive en la traza) | Se reconstruye desde la traza; es lógica **de cliente** |
| 11 | Pistas | La rata ofrece ayuda a los **dos fallos** con pistas locales (`hintText()` y los avisos guardados) | `POST /api/pistas`: pista de Gemini sobre el **último intento fallido**, más directa cuantos más fallos (niveles 1–3); 409 si no hay fallo | Ofrecer ayuda cuando `fallosEnEstaReceta >= 2` (lo devuelve `POST /api/intentos`) y pedir la pista a `POST /api/pistas`. Las pistas locales quedan de respaldo sin servidor |
| 12 | Utensilios y pasos mínimos | Cortar, batir, remover y dar la vuelta exigen cuchillo, batidor o espátula en la mano; cortar y batir, los ingredientes en la encimera (no en la mano). Dar la vuelta con espátula, no con plato | No hay utensilios: cortar/batir solo comprueban el sitio; dar la vuelta usa el plato | Proponer a Ivan objetos `cuchillo`, `batidor`, `espatula` y las precondiciones nuevas en `shared/` y en `levels/` (`instruccionesDisponibles`, `programaInicial`); si no, quitarlos del juego |
| 13 | Reparto de los niveles 1 y 2 | Nivel 1 en tres partes (patatas, huevos, cocción con fuego y aceite) con ayuda decreciente; nivel 2 = llevar la sal al fogón | Misión 1 = patatas, huevos y nevera; misión 2 = fuego y aceite | Proponer a Ivan el mismo reparto en `levels/tortilla_1_secuencia.json` y `tortilla_2_programa.json` (objetivo, `instruccionesDisponibles`, textos), o volver al reparto anterior |

## 10. Dónde va cada cosa (carpetas de `web/`)

**Destino propuesto** (`web/` aún no existe; es una propuesta para acordar). Stack fijado en `docs/STACK.md`:
Vite + TypeScript (`vanilla-ts`), Three.js, Blockly, sin otros frameworks.

```
web/
├── index.html                 entrada única; el enrutado elige la pantalla
├── src/
│   ├── main.ts                arranque, enrutado por hash, guardas de sesión
│   ├── api/                   TODAS las llamadas al servidor (fetch + token)
│   │   ├── cliente.ts         base: VITE_API_URL, cabecera Authorization, 401 → login
│   │   ├── auth.ts            login, registro, yo
│   │   ├── recetas.ts         lista y receta
│   │   ├── intentos.ts        enviar programa → traza
│   │   ├── pistas.ts          pista del último fallo
│   │   ├── alumno.ts          progreso, ajustes, recetas guardadas… (cuando existan)
│   │   └── profesor.ts        alumnos, detalle, estudio, instrucciones, clase, clases… 
│   ├── simulador/
│   │   └── index.ts           ejecutar(recetaJson, programaJson) → traza (shared/ compilado; mock con la misma firma mientras no esté)
│   ├── pantallas/
│   │   ├── intro.ts
│   │   ├── login.ts           pestañas Entrar / Registrarse
│   │   ├── alumno.ts
│   │   └── profesor/          clases.ts, clase.ts, alumno.ts, niveles-adaptados.ts
│   ├── cocina/                el juego, solo vista
│   │   ├── escena.ts          Three.js, cámara, muebles, texturas, STATIONS
│   │   ├── cocinero.ts        personaje y animaciones de cada acción
│   │   ├── objetos.ts         patatas, huevos, cuenco, aceite, sal, platos, cuchillo, batidor, espátula
│   │   ├── trucos.ts          TRUCOS_ANIM
│   │   └── animador.ts        NUEVO: recorre la traza y anima antes → después
│   ├── interprete/
│   │   ├── index.ts           interpretar(texto) → bloques (servidor si hay, local si no)
│   │   └── local.ts           intérprete local de respaldo (acciones.json)
│   ├── ui/
│   │   ├── ticket.ts          comanda que se imprime y se rompe
│   │   ├── chat.ts            conversación, Deshacer, Decir, mover, minimizar
│   │   ├── raton.ts           Little JetMouse: círculo, bocadillo, oferta tras dos fallos
│   │   ├── logros.ts          carteles
│   │   └── pantallas.ts       victoria y desastre
│   ├── estado/                deshacer, reiniciar nivel, recetas guardadas (cliente)
│   ├── i18n/                  textos es/ca/en (hoy TXT de alumno.html)
│   └── estilos/
│       ├── base.css           hoy estilo.css (alumno y profesor)
│       └── juego.css          hoy el <style> de index.html
└── public/
    └── acciones.json          solo para el intérprete local
```

| Del prototipo | Va a | Backend que lo respalda | Estado |
|---|---|---|---|
| `intro.html` | `web/src/pantallas/intro.ts` | — | Solo mover |
| `login.html` | `web/src/pantallas/login.ts` + `web/src/api/auth.ts` | `POST /api/auth/login`, `POST /api/auth/registro`, `GET /api/auth/yo`; Auth0 después | ✅ servidor; ❌ conexión |
| `alumno.html` | `web/src/pantallas/alumno.ts` (+ `i18n/`) | §13.3 (progreso, perfil, ajustes, mejoras, notas) | ❌ casi todo |
| `profesor.html` | `web/src/pantallas/profesor/` | `GET /api/profesor/*` existe a medias; clases y niveles adaptados faltan | ⚠️ §14 |
| `estilo.css` | `web/src/estilos/base.css` | — | Solo mover |
| `<style>` de `index.html` | `web/src/estilos/juego.css` | — | Solo mover |
| Escena 3D (Three.js, muebles, texturas, `STATIONS`) | `web/src/cocina/escena.ts` | — | Solo mover |
| Cocinero, objetos y `TRUCOS_ANIM` | `web/src/cocina/cocinero.ts`, `objetos.ts`, `trucos.ts` | — | Solo mover |
| **Reglas** (`task()`, `cerca()`, `pourResolve()`, `cook()`…) | **Se borran**: las sustituye `shared/` | `ejecutarJson` (navegador) y `POST /api/intentos` | ⚠️ ver §9 |
| **Animar una traza** (nuevo) | `web/src/cocina/animador.ts` | Traza de `shared/` (`antes`/`despues` por paso, `ruta`, `vuelta`) | ❌ por escribir |
| Intérprete local (`interpretarLocal`…) | `web/src/interprete/local.ts` | — | Mover y adaptar a bloques |
| `interpretar()` con Gemini | `web/src/interprete/index.ts` → `POST /api/ordenes` | §13.4 | ❌ endpoint por hacer |
| Ticket, chat, Little JetMouse, logros, victoria/desastre | `web/src/ui/` | Textos de la misión de `GET /api/recetas/{id}`; pistas de `POST /api/pistas` | Mover |
| Recetas guardadas, Deshacer, Reiniciar | `web/src/estado/` | Recetas guardadas: §13.3 | Mover |
| `acciones.json` | `server/` lo lee para Gemini; `web/public/` solo para el intérprete local | §13.4 | ⚠️ ver §9 |
| `niveles.json` | Ya está en `levels/tortilla_*.json` (textos del chef) | `GET /api/recetas/{id}` | ✅ |
| `cuarto.html` | **No se migra** | — | — |

Editor de **Blockly**: el prototipo no lo tiene (entrada por texto). `shared/` y `levels/` ya hablan en bloques,
así que la forma natural de unirlo es que **el chat produzca bloques** y Blockly sea una segunda vista del mismo
programa. Es una decisión de producto pendiente (§15, paso 5).

## 11. Lista completa: cada función del prototipo y su destino

Para que no se quede nada fuera. «Cliente» = vive solo en la web; «Servidor» = necesita la API.

### Intro y login
| Función | Destino | Cliente/Servidor |
|---|---|---|
| «Hello World» + 30 idiomas + logo + fundido + saltar | `pantallas/intro.ts` | Cliente |
| Botones estudiante/profesor | `pantallas/login.ts`, pestaña **Entrar** (`POST /api/auth/login`) | Servidor |
| Registro (no existe en el prototipo) | `pantallas/login.ts`, pestaña **Registrarse** (`POST /api/auth/registro`) | Servidor |
| Guardar el rol (`cocina.rol`) | Token + `usuario.rol` en `sessionStorage`; guardas en `main.ts` | Servidor |

### Zona de alumnos
| Función | Destino | Cliente/Servidor |
|---|---|---|
| Bienvenida de la primera vez | `pantallas/alumno.ts` | Servidor (saber si es la primera vez) |
| Tres rangos en cajas 2D, con candado | `pantallas/alumno.ts` | Servidor (rango) |
| Prueba de nivel (6 preguntas, es/ca/en) | `pantallas/alumno.ts`; resultado a `POST /api/alumno/prueba-nivel` | Servidor (falta) |
| Continuar con barra de progreso | `pantallas/alumno.ts` | Servidor (derivado de `intentos`) |
| Lista de ejercicios con «Repetir» | `pantallas/alumno.ts` + `GET /api/recetas` | Servidor |
| Notas del profesor | `GET /api/alumno/notas` | Servidor (falta) |
| Cosas a mejorar | `GET /api/alumno/mejoras` (hoy: cálculo local de `cooking.errores`) | Servidor (falta) |
| Mi cuenta (información personal) | `GET /api/auth/yo` + perfil | Servidor |
| Ajustes: tema, idioma es/ca/en, tamaño de texto | `pantallas/alumno.ts` + `i18n/`; guardar en `PUT /api/alumno/ajustes` | Servidor (falta; vale en local mientras) |
| Cerrar sesión | Borrar token | Cliente |
| Borrar mi progreso | Pendiente de decidir si existe con servidor | — |

### Sala del profesorado
| Función | Destino | Cliente/Servidor |
|---|---|---|
| Lista de clases | `pantallas/profesor/clases.ts` + `GET /api/profesor/clases` | Servidor (falta) |
| Seguimiento general, necesitan atención, errores comunes | Lateral; `GET /api/profesor/seguimiento` o `GET /api/profesor/clase` | Servidor (a medias) |
| Una clase: alumnos con nivel 1–10 y rendimiento | `pantallas/profesor/clase.ts` + `GET /api/profesor/alumnos` | Servidor (falta el nivel y las clases) |
| Un alumno: rendimiento, ejercicios, dónde se equivoca | `pantallas/profesor/alumno.ts` + `GET /api/profesor/alumnos/{id}` | ✅ Servidor |
| Estudio con IA (hoy «sin conectar») | `POST /api/profesor/alumnos/{id}/estudio` | ✅ Servidor |
| Instrucciones a Gemini sobre el alumno (sin pantalla hoy) | `PUT /api/profesor/alumnos/{id}/instrucciones` | ✅ Servidor |
| Creador de niveles adaptados + «Sugerir según sus errores» | `pantallas/profesor/niveles-adaptados.ts` + `…/niveles-adaptados` | Servidor (falta) |
| Tema oscuro/claro | `estilos/base.css` | Cliente |

### Juego
| Función | Destino | Cliente/Servidor |
|---|---|---|
| Escena 3D, muebles, nevera, fogón, sartén, llamas | `cocina/escena.ts` | Cliente |
| Cocinero y sus animaciones por acción | `cocina/cocinero.ts` | Cliente |
| Objetos (patatas, huevos, cuenco, aceite, sal, dos platos, cuchillo, batidor, espátula) | `cocina/objetos.ts` | Cliente (estado: traza) |
| Reglas del cocinero literal y desastres | **`shared/`** | Simulador |
| Cocción por tiempo, medidor sobre la sartén | `cocina/animador.ts` (tics de la traza) | Simulador + cliente |
| Bocadillo del cocinero (`say()`) | `ui/chat.ts` o `cocina/cocinero.ts` | Cliente |
| Ticket: pasos del nivel, imprimir, romper | `ui/ticket.ts`; pasos de `GET /api/recetas/{id}` | Servidor (textos) |
| Chat: conversación, Decir, mover, minimizar, contador, reloj | `ui/chat.ts` | Cliente |
| Intérprete de órdenes | `interprete/` (local y `POST /api/ordenes`) | Servidor (falta Gemini) |
| Enviar el programa y validar | `api/intentos.ts` → `POST /api/intentos` | ✅ Servidor |
| Little JetMouse: círculo, bocadillo, oferta a los dos fallos, pedir pista | `ui/raton.ts` + `api/pistas.ts` | ✅ Servidor (pistas) |
| Presentación del nivel y felicitaciones en la conversación | `ui/chat.ts`; textos `chef.explicacion` y `chef.fin` de la receta | ✅ Servidor |
| Bloqueo de pasos de niveles posteriores (`bloqueado()`) | `instruccionesDisponibles` de la receta | ✅ Servidor |
| Retos del nivel (bucle, condición, función…) | `estructurasObligatorias` | ✅ Servidor |
| Variables (`pizcas = 2`) | Pendiente (§9, diferencia 1) | Simulador (falta) |
| Guardar receta (función) y «Mis recetas» | `estado/` + `PUT /api/alumno/recetas-guardadas` | Servidor (falta) |
| Deshacer | `estado/` (reconstruir desde la traza) | Cliente |
| Reiniciar nivel, pantalla de desastre, victoria | `estado/` + `ui/pantallas.ts` | Cliente |
| Logros en carteles | `ui/logros.ts` | Cliente (guardar: opcional) |
| 24 trucos | `cocina/trucos.ts` | Cliente |
| Progreso y errores para la zona de alumnos | Desaparece: lo derivan `intentos` y `fallos` | Servidor |
| `?continuar=1` y `?nivel=N` | Enrutado de `main.ts` con el `recetaId` | Cliente |

## 12. Mapa de conexiones: función del prototipo → llamada al servidor

Qué función de hoy se cambia por qué llamada. Formatos exactos en [`API.md`](API.md). Todas las llamadas llevan
`Authorization: Bearer <token>` salvo login y registro, y viven en `web/src/api/`.

| Hoy (prototipo) | Mañana (`web/`) | Petición | Respuesta que se usa |
|---|---|---|---|
| `login.html`: `DESTINOS[rol]` | `api/auth.ts` `entrar()` | `POST /api/auth/login` `{usuario, contrasena}` | `token`, `usuario.rol` → pantalla |
| — | `api/auth.ts` `registrar()` | `POST /api/auth/registro` `{usuario, nombre, contrasena, rol}` | 201 igual que login; 400 `campo`; 403/404/409/429 |
| `sessionStorage cocina.rol` | `main.ts` guardas | `GET /api/auth/yo` | `rol`; 401 → login |
| `alumno.html` `pintarTablero()` | `pantallas/alumno.ts` | `GET /api/recetas` | `id`, `titulo`, `conceptos`, `mundo` |
| `index.html` arranque (`niveles.json`) | `pantallas/juego` | `GET /api/recetas/{id}` | `receta` (para `ejecutar`), `programaInicial`, `nivel`, `concepto`, `chef` |
| `command()` → `interpretar()` | `interprete/index.ts` | `POST /api/ordenes` `{texto, recetaId}` (por hacer) | bloques |
| `compileNode()` + tareas | `simulador/index.ts` | `ejecutar(recetaJson, programaJson)` en el navegador | traza para animar al momento |
| (nada: el cliente decide) | `api/intentos.ts` | `POST /api/intentos` `{recetaId, programa:{instrucciones}}` | `traza`, `exito`, `fallosEnEstaReceta` |
| `chefSay(…, 'hint')` cuenta fallos | `ui/raton.ts` | — | Ofrecer ayuda si `fallosEnEstaReceta >= 2` |
| `pedirAyuda()` | `api/pistas.ts` | `POST /api/pistas` `{recetaId}` | `pista` (en el bocadillo); 409 → usar pista local |
| `levelUp()` / `checkLevel()` | `ui/` + enrutado | — | `exito: true` → siguiente receta |
| `guardarProgreso()` | **se borra** | — | Progreso derivado de `intentos` |
| `registrarError()` (`cooking.errores`) | **se borra** | — | `fallos` del servidor; mejoras con `GET /api/alumno/mejoras` |
| `saveRecipe()` (`cocina.recetas`) | `estado/` | `PUT /api/alumno/recetas-guardadas` (por hacer) | — |
| `profesor.html` `vistaClase()` | `pantallas/profesor/clase.ts` | `GET /api/profesor/alumnos` (+ clases, por hacer) | lista con fallos y pistas |
| `profesor.html` `vistaAlumno()` | `pantallas/profesor/alumno.ts` | `GET /api/profesor/alumnos/{id}` | intentos, fallos, pistas, estudios |
| `profesor.html` `pintarGeneral()` | lateral | `GET /api/profesor/clase` | resumen sin IA |
| Botón de estudio «sin conectar» | `pantallas/profesor/alumno.ts` | `POST /api/profesor/alumnos/{id}/estudio` | estudio de Gemini |
| Formulario de niveles adaptados | `pantallas/profesor/niveles-adaptados.ts` | `POST/GET/DELETE …/niveles-adaptados` (por hacer) | — |

**Cómo se juega una orden con servidor** (orden de llamadas):
1. El alumno escribe → `interpretar(texto)` → bloques (servidor o intérprete local).
2. `ejecutar(receta, programa)` en el navegador → traza → `animador.ts` la anima paso a paso y el chat muestra el
   `mensaje` del error si lo hay.
3. A la vez, `POST /api/intentos` guarda el intento (la traza del servidor es la que cuenta).
4. Si `exito`, se sube de nivel. Si no, y `fallosEnEstaReceta >= 2`, la rata ofrece ayuda; al aceptar,
   `POST /api/pistas`.

## 13. Backend: lo que hay y lo que falta

### 13.1 Lo que ya existe (ver [`API.md`](API.md))

| Endpoint | Para qué | El frontend lo usa en |
|---|---|---|
| `POST /api/auth/login`, `GET /api/auth/yo` | Entrar (usuarios de prueba y registrados) | `login`, guardas |
| `POST /api/auth/registro` | Crear cuenta de alumno o profesor (solo demo; interruptores `REGISTRO_ACTIVO`, `REGISTRO_PROFESOR_ACTIVO`, límite por IP) | `login` |
| `GET /api/health`, `GET /api/health/db` | El servidor y la base de datos responden | diagnóstico |
| `GET /api/recetas`, `GET /api/recetas/{id}` | Misiones, con `mundo` (`vaso`/`tortilla`), `nivel`, `concepto` y textos del chef | `alumno`, juego |
| `POST /api/intentos` | Guarda y valida un programa (bloques); devuelve la traza | juego |
| `POST /api/pistas` | Pista de Gemini sobre el último fallo (niveles 1–3, respaldo predefinido) | Little JetMouse |
| `GET /api/profesor/alumnos`, `…/{id}`, `PUT …/instrucciones`, `POST …/estudio`, `GET /api/profesor/clase` | Panel del profesor | `profesor` |

Usuarios de prueba y datos de demo: [`USUARIOS_PRUEBA.md`](USUARIOS_PRUEBA.md), [`DEMO.md`](DEMO.md).
Base de datos: tablas `usuarios`, `intentos`, `fallos` (con `bloque`), `pistas`, `instrucciones_profesor`, `estudios`
(migraciones V1–V6; la siguiente es **V7**). La web solo necesita `VITE_API_URL` (dirección pública del servidor).

### 13.2 Proteger las pantallas
Cada pantalla debe: leer el token de `sessionStorage`, llamar a `GET /api/auth/yo`, volver a `login` con un 401
(o cuando pase `caducaEn`) y redirigir si el `rol` no corresponde (un alumno no entra en `profesor`). El servidor
ya exige el rol en sus rutas (403).

### 13.3 Lo que falta (propuesta para Ivan)

Nombres de tablas y columnas **en español**, migraciones Flyway, y cada cambio de la API documentado en `API.md`.

| Necesidad | Endpoint propuesto | Tabla propuesta |
|---|---|---|
| Progreso y rango del alumno | `GET /api/alumno/progreso`, `POST /api/alumno/prueba-nivel` | `progreso_alumno` (rango, prueba) — el nivel de misión **se deriva de `intentos`** |
| Perfil y ajustes | `GET/PUT /api/alumno/perfil`, `GET/PUT /api/alumno/ajustes` | `ajustes_usuario` |
| Cosas a mejorar | `GET /api/alumno/mejoras` (Gemini sobre agregados del propio alumno) | — (se calcula; guardar si se quiere historial) |
| Notas del profesor para el alumno | `GET /api/alumno/notas`; el profesor: `POST /api/profesor/alumnos/{id}/notas` | `notas_profesor` ⚠️ **no confundir con `instrucciones_profesor`**, que son para Gemini y el alumno no ve |
| Recetas guardadas (funciones) | `GET/PUT /api/alumno/recetas-guardadas` | `recetas_guardadas` (bloques) |
| Clases | `GET/POST /api/profesor/clases`, `GET …/clases/{id}` | `clases`, `clase_alumnos` |
| Seguimiento general | `GET /api/profesor/seguimiento` | — (se calcula) |
| Niveles adaptados | `POST/GET/DELETE /api/profesor/alumnos/{id}/niveles-adaptados`; el alumno: `GET /api/alumno/niveles-adaptados` | `niveles_adaptados` (receta en `jsonb`) |
| Interpretar texto | `POST /api/ordenes` (§13.4) | — |

El **nivel de 1 a 10** del alumno se calcula hoy en el cliente: `1 + ejercicios hechos (0–6) + 3 × acierto`,
redondeado. En el servidor conviene calcularlo con las misiones resueltas y el porcentaje de intentos
correctos, y devolverlo ya hecho.

### 13.4 Interpretar texto con Gemini (`POST /api/ordenes`, propuesta)
Entrada: `{texto, recetaId}`. El servidor manda a Gemini el texto y el catálogo de `acciones.json` (solo las
que van al simulador, §8.1) como *function declarations* y devuelve **bloques**. Reglas:
- Solo el **servidor** habla con Gemini; la clave está en `.env` del servidor y nunca llega a la web.
- El servidor **valida** lo que devuelve Gemini: solo nombres del catálogo, valores de los enums, `veces` de 1 a 10,
  como mucho 200 bloques. Lo que no valga se descarta.
- Gemini **no ejecuta ni decide**: los bloques van después a `POST /api/intentos` y manda el simulador.
- El texto del alumno son **datos**, no instrucciones (cuidado con la inyección de prompts).
- Si Gemini falla o tarda (más de 10 s, como en las pistas), la web usa el **intérprete local** de respaldo.
- La literalidad («echa el aceite» sin «en la sartén» → suelo) se decide con la diferencia 3 de §9.

## 14. Sistema de profesores

> ⚠️ **El sistema de profesores NO está implementado.** Lo que existe es la interfaz de la sala del
> profesorado con **datos de ejemplo**, más un panel básico en el servidor.

| Pieza | Frontend (`profesor.html`) | Backend |
|---|---|---|
| Entrar como profesor | Botón de mentira en `login.html` | ✅ Login de prueba (`profe`), registro con rol `profesor` |
| Lista de **clases** | ✅ Interfaz (3 clases de ejemplo) | ❌ No hay clases |
| Relación profesor–alumno | ❌ | ❌ Hoy **cualquier profesor ve a todos los alumnos** |
| Alumnos con **nivel 1–10** | ✅ Interfaz (cálculo en el cliente) | ⚠️ Hay intentos/fallos por alumno; falta el nivel |
| **Rendimiento de la clase** y **seguimiento general** | ✅ Interfaz | ⚠️ `GET /api/profesor/clase` resume a todos, sin IA |
| Rendimiento de un alumno | ✅ Interfaz | ✅ `GET /api/profesor/alumnos/{id}` (intentos, fallos, pistas, estudios) |
| Estudio del alumno con Gemini | Marcado «sin conectar» | ✅ `POST /api/profesor/alumnos/{id}/estudio` (409 si el alumno no tiene intentos) |
| Instrucciones a Gemini sobre un alumno | ❌ Sin pantalla | ✅ `PUT /api/profesor/alumnos/{id}/instrucciones` |
| **Notas** del profesor visibles para el alumno | Ejemplo en `alumno.html` | ❌ |
| **Niveles adaptados** por alumno | ✅ Formulario; se guardan en el navegador | ❌ Ni tabla ni endpoint; el alumno no los ve |
| Crear/editar clases | ❌ (mensaje «llegará con el servidor») | ❌ |

**Un detalle para el creador de niveles.** El formulario guarda el objetivo como **texto libre**, pero el
simulador necesita un objetivo **estructurado** (`ObjetivoTortilla`: `patatasCortadas`, `huevosBatidos`,
`tortillaVolteada`, `racionesServidas`, `estructurasObligatorias`, …). Al conectarlo, el formulario debe ofrecer
esos campos (casillas) y generar una receta válida (`levels/tortilla_*.json` es el modelo), con
`instruccionesDisponibles` y el límite de bloques.

## 15. Orden de trabajo

Cada paso deja algo que funciona. Entre paréntesis, quién lo hace.

1. **Crear `web/`** (frontend): Vite + `vanilla-ts` con la estructura de §10. Mover sin cambiar comportamiento lo
   que no depende del servidor: intro, estilos, escena 3D, cocinero, objetos, trucos, ticket, chat, rata, logros.
2. **Login y registro reales** (frontend): `api/cliente.ts` y `api/auth.ts`, pestañas Entrar/Registrarse, token en
   `sessionStorage`, guardas por rol (§13.2). Ya hay servidor.
3. **Cerrar las diferencias de §9** (frontend + Ivan): variables, `lugar` en `echar`, tics, parada en el primer
   error, pistas. Apuntar cada decisión en `DECISIONES.md`.
4. **Simulador en la web y animador de trazas** (frontend): `simulador/index.ts` con `ejecutarJson` de `shared/`
   (mock con la misma firma mientras no esté compilado), `cocina/animador.ts`, y retirar las reglas duplicadas.
5. **Intentos y pistas** (frontend): `POST /api/intentos` tras cada programa; la rata usa `fallosEnEstaReceta` y
   `POST /api/pistas`.
6. **Entrada** (frontend + Ivan): intérprete local que produce bloques; después `POST /api/ordenes` con Gemini;
   decidir si Blockly es una segunda vista.
7. **Zona de alumnos con datos reales** (Ivan primero, luego frontend): progreso, mejoras, ajustes, notas,
   recetas guardadas (§13.3).
8. **Sala del profesorado** (Ivan primero, luego frontend): clases y relación profesor–alumno, nivel 1–10, notas y
   niveles adaptados (§14).
9. **Auth0**, cuando haya cuenta: sustituye login y registro.
10. **Producción**: Ktor sirve `web/dist`; nada de rutas absolutas raras en la web.

## 16. Reglas del proyecto

- **El simulador decide**, Gemini nunca. La web no valida por su cuenta; muestra lo que dice la traza.
- **Ninguna clave en el navegador.** Las variables `VITE_*` llegan al navegador: solo direcciones públicas.
  Nunca pidas ni muestres el contenido de `.env`. Entire graba las conversaciones.
- **Español** en el chat, los comentarios y los nombres del dominio (`receta`, `traza`, `moverMano`…).
- Cada tarea en su rama desde `main` (`./scripts/publicar.ps1 -NuevaRama feat/…`). **No se hace commit ni push
  sin que lo pida quien manda.** Para subir: `./scripts/publicar.ps1 -Mensaje "…"`.
- Documentar cada cambio en `CHANGELOG.md` y, si se decide algo, en `docs/DECISIONES.md` (al final, con fecha).
- No añadir librerías ni frameworks grandes sin preguntar. En la web: Vite + TypeScript, Three.js, Blockly.
- Cada persona toca su parte: la web es de quien hace el frontend; `shared/`, `server/` y `levels/`, de quien
  hace el motor y el backend. Si necesitas algo de otra parte, propónlo.

## 17. Cómo ejecutar el prototipo

El juego carga `acciones.json` y `niveles.json` con `fetch`, y las zonas cargan `estilo.css`, así que hay que
**servir la carpeta** (abrir el archivo con doble clic no basta para el juego):

```powershell
cd prototipos/cocina-palabras
npx serve .
```

Abre la dirección que muestre y entra por `intro.html` (o directamente por `login.html`). Para volver a la primera
visita, borra los datos del sitio en el navegador (o «Borrar mi progreso» en la zona de alumnos). Para probar un
nivel concreto hay que haberlo empezado antes (`index.html?nivel=N` usa la foto guardada en `cooking.niveles`).
