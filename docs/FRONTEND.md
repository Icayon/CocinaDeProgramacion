# Frontend: guía de integración

Esta guía describe **todo el frontend que existe hoy** (el prototipo `prototipos/cocina-palabras/`), lo que ya
hace el backend y **dónde va cada pieza** cuando se unan. Está escrita para que una persona o una IA pueda
tocar una parte sin leer todo el código.

> **Resumen en cuatro frases.** El frontend de hoy es un prototipo estático (HTML + CSS + JavaScript, Three.js
> desde CDN) con cinco pantallas: intro, login temporal, zona de alumnos, sala del profesorado y el juego de la
> cocina. No hay `web/` (Vite + TypeScript) todavía. El servidor de Ivan ya tiene el simulador de la tortilla
> (`shared/`), 5 misiones (`levels/tortilla_*.json`), login, intentos, pistas con Gemini y un panel del profesor.
> Hoy el prototipo **no habla con el servidor**: guarda todo en el navegador y decide él mismo si algo sale bien.

## Índice

1. [Cómo usar esta guía con una IA](#1-cómo-usar-esta-guía-con-una-ia)
2. [Estado actual](#2-estado-actual)
3. [Archivos del prototipo](#3-archivos-del-prototipo)
4. [Flujo de pantallas](#4-flujo-de-pantallas)
5. [Las pantallas una a una](#5-las-pantallas-una-a-una)
6. [El juego por dentro](#6-el-juego-por-dentro)
7. [Datos que guarda el navegador](#7-datos-que-guarda-el-navegador)
8. [Contratos: acciones, niveles y programas](#8-contratos-acciones-niveles-y-programas)
9. [Diferencias entre el prototipo y el simulador de `shared/`](#9-diferencias-entre-el-prototipo-y-el-simulador-de-shared)
10. [Dónde va cada cosa](#10-dónde-va-cada-cosa)
11. [Backend: lo que hay y lo que falta](#11-backend-lo-que-hay-y-lo-que-falta)
12. [Sistema de profesores](#12-sistema-de-profesores)
13. [Orden de trabajo recomendado](#13-orden-de-trabajo-recomendado)
14. [Reglas del proyecto](#14-reglas-del-proyecto)
15. [Cómo ejecutar el prototipo](#15-cómo-ejecutar-el-prototipo)

---

## 1. Cómo usar esta guía con una IA

Antes de cambiar nada, lee en este orden: `README.md`, esta guía, [`ARQUITECTURA.md`](ARQUITECTURA.md) y
[`API.md`](API.md). Después, busca tu tarea en esta tabla:

| Si te piden… | Mira | Toca |
|---|---|---|
| Cambiar cómo se ve la zona de alumnos o la del profesor | §3, `estilo.css` | `prototipos/cocina-palabras/estilo.css` y la página |
| Añadir una acción o un truco que el cocinero entiende | §8.1, §6 | `acciones.json` **y** `index.html` (`HANDLERS`) |
| Cambiar un nivel, sus pasos o sus textos | §8.2 | `niveles.json` (y `levels/tortilla_*.json` en el servidor) |
| Cambiar una regla de la cocina (qué falla y cuándo) | §9 | **`shared/` (Kotlin)**, no el JavaScript del prototipo |
| Conectar una pantalla al servidor | §10, §11 | `web/src/api/` + la pantalla |
| Guardar algo que hoy está en `localStorage` | §7, §11 | tabla nueva + endpoint (§11.3) |
| Algo del profesorado | §12 | todo el sistema falta en el backend |
| Hablar con Gemini | §11.4 | solo el servidor: **nunca** una clave en la web |

Reglas que no se discuten (detalle en §14): el **simulador decide** si algo sale bien (Gemini nunca); ninguna
clave en el navegador; todo en español; los cambios se documentan en `CHANGELOG.md`.

## 2. Estado actual

| Parte | Estado |
|---|---|
| Intro, login temporal, zona de alumnos, sala del profesorado, juego | ✅ Prototipo estático en `prototipos/cocina-palabras/` |
| `web/` (Vite + TypeScript + Three.js + Blockly) | ❌ No existe todavía |
| Conexión del frontend con el servidor | ❌ Ninguna: todo va a `localStorage`/`sessionStorage` |
| Login real (usuario/contraseña de prueba) | ✅ En el servidor (`POST /api/auth/login`); ❌ el prototipo no lo usa |
| Auth0 | ❌ El login del prototipo es de mentira (dos botones) |
| Simulador de la tortilla, 5 misiones, intentos, pistas Gemini | ✅ Servidor y `shared/` (Ivan) |
| Interpretar texto con Gemini (chat → bloques) | ❌ Hoy lo hace un intérprete local en JavaScript |
| Zona de alumnos con datos reales (progreso, mejoras, notas) | ❌ Datos y notas de ejemplo |
| **Sistema de profesores** | ⚠️ **No implementado**: ver §12 |

**Datos de ejemplo.** La sala del profesorado (3 clases, 18 alumnos) y las «notas del profesor» de la zona de
alumnos son inventadas. Las dos páginas lo avisan con una etiqueta.

## 3. Archivos del prototipo

Todo está en `prototipos/cocina-palabras/` (sin compilar; se sirve como archivos estáticos).

| Archivo | Qué es |
|---|---|
| `intro.html` | Intro animada: «Hello World», 30 idiomas, logo JetBrains y fundido |
| `login.html` | Login temporal con la marca «Auth0» y dos botones (estudiante / profesor) |
| `alumno.html` | Zona de alumnos: rangos, prueba de nivel, continuar/repetir, notas, mejoras, cuenta y ajustes |
| `profesor.html` | Sala del profesorado: clases, seguimiento general, alumnos con nivel 1–10, niveles adaptados |
| `index.html` | **El juego** (cocina 3D, chat, ticket, chef, logros). ~2400 líneas en un solo archivo |
| `estilo.css` | Estilo sobrio compartido por `alumno.html` y `profesor.html`: paleta de JetBrains (#19191C, #27282C, azul #3574F0; verde y rojo solo para estados), sin degradados ni sombras |
| `acciones.json` | Catálogo de lo que entiende el cocinero (acciones, vocabulario, condiciones, estructuras, trucos) |
| `niveles.json` | Los 6 niveles: pasos, reto, textos del chef |
| `cuarto.html` | Primera prueba (una habitación con un personaje). No forma parte del producto |
| `README.md`, `HISTORIAL.md` | Qué es, y qué se pidió y se hizo en cada vuelta |

Cada página lleva su JavaScript dentro del propio HTML. Tipografías: la del sistema en alumno y profesor; JetBrains
Mono en la intro; Inter en el login; Courier Prime, JetBrains Mono y Rye en el juego. Three.js r128 se carga desde cdnjs.

## 4. Flujo de pantallas

```
intro.html ──(fundido, ~9 s o «Saltar»)──► login.html ──┬─ «Entrar como estudiante» ─► alumno.html ──► index.html
                                                         └─ «Entrar como profesor»  ─► profesor.html

alumno.html ──► index.html              (primera vez / «Empezar a cocinar»)
alumno.html ──► index.html?continuar=1  (sigue en el último nivel, desde su principio)
alumno.html ──► index.html?nivel=N      («Repetir» el nivel N)
index.html  ──► alumno.html             (botón «Ir a mi zona» al terminar)
profesor.html: #/                       clases
               #/clase/{claseId}        una clase
               #/alumno/{claseId}/{alumnoId}   un alumno
```

`login.html` guarda el papel elegido en `sessionStorage` (`cocina.rol`). Hoy ninguna página lo comprueba:
**cualquiera puede abrir cualquier URL**. Cuando haya login real, cada pantalla debe exigir token y rol (§11.1).

## 5. Las pantallas una a una

### 5.1 `intro.html`
Muestra «Hello World» 2 s, después el saludo en 30 idiomas en 3 s (catalán primero) con «Cooking Code» fijo
debajo, el logo de JetBrains que se difumina y un fundido hacia el color de la siguiente pantalla
(constantes `SIGUIENTE` y `COLOR_SIGUIENTE`). Se salta con botón, clic, Intro o Escape. **No depende del
backend.** Destino: pantalla `Intro` de `web/` (§10).

### 5.2 `login.html`
Dos botones. `DESTINOS = { estudiante: 'alumno.html', profesor: 'profesor.html' }`. **Debe sustituirse** por el
login real: formulario (o Auth0) → `POST /api/auth/login` → token en `sessionStorage` → redirección según
`usuario.rol` (`alumno` → zona de alumnos, `profesor` → sala del profesorado).

### 5.3 `alumno.html` (zona de alumnos)
- **Primera vez** (`cooking.alumno.visitado` falso): bienvenida, tres rangos en cajas 2D (Pinche/Básico,
  Cocinero/Aprendiz, Chef/Moderado; solo el primero abierto) y el botón «Hacer prueba de nivel».
- **Prueba de nivel**: 6 preguntas de lógica literal (`PRUEBA`). 4–5 aciertos desbloquean Cocinero; 6, también Chef.
  Terminar el nivel 6 del juego desbloquea Cocinero.
- **Vez siguiente**: saludo, «Continuar» con barra de progreso, lista de ejercicios con «Repetir», **notas del
  profesor** (de ejemplo), **cosas a mejorar** (calculadas en local a partir de `cooking.errores`; el sitio
  de Gemini está marcado «sin conectar») y el panel **Mi cuenta** (información personal y configuración).
- **Ajustes**: tema oscuro/claro/sistema, idioma (es, ca, en: toda la interfaz), tamaño de texto, cerrar sesión
  y borrar progreso.
- Solo el rango Pinche tiene contenido; entrar en Cocinero o Chef dice «en preparación».

Funciones principales: `pintar()` (repinta todo), `pintarCubos()`, `pintarTablero()`, `pintarMejoras()`,
`abrirPrueba()` / `resultadoPrueba()`, `abrirCuenta()`, `ajustar()`, `elegirRango()`. Textos en tres idiomas en
`TXT`; la función `t(clave)` los lee.

### 5.4 `profesor.html` (sala del profesorado)
Ver §12. Tres vistas por `location.hash`: lista de clases, una clase (alumnos con **nivel 1–10** y al lado el
**rendimiento de la clase**) y un alumno (rendimiento + **creador de niveles adaptados**). Al lateral, siempre
visible, el **seguimiento general** de todas las clases. Funciones: `vistaClases()`, `vistaClase()`,
`vistaAlumno()`, `pintarGeneral()`, `stats()`, `nivelDe()`, `sugerencia()`.

### 5.5 `index.html` (el juego)
Escena 3D de una cocina en vista lateral (cámara ortográfica) con un cocinero que obedece órdenes escritas.
Elementos de pantalla: **ticket** de comanda (pasos del nivel; se imprime y se rompe), **chat flotante** de
dos paneles (conversación y Little JetMouse), **carteles de logros**, **pizarra** de variables en la pared,
**pantalla de desastre** y botones **Deshacer** y **Guardar** (receta reutilizable). Detalle en §6.

- **La rata ayuda solo si se le pide**: botón «Pedir pista» o escribir «pista». Nada de avisos por inactividad ni
  consejos tras un error; la pista que sale tiene en cuenta el último problema (`chefSay()` guarda en silencio las
  de tipo `hint`; `pedirAyuda()` las muestra).
- **Solo PC**: no hay diseño para móvil.

## 6. El juego por dentro

`index.html` es un solo archivo. Se lee de arriba abajo en estas secciones (están marcadas con comentarios
`/* ====== … ====== */`):

| Sección | Qué hay | Funciones/objetos clave |
|---|---|---|
| Datos | Carga `acciones.json` y `niveles.json` | `ACCIONES`, `NIVELES`, `STEPS` |
| Three.js | Escena, cámara ortográfica, texturas dibujadas en canvas, muebles, nevera, fogón, pizarra | `resize()`, `canvasTex()`, `STATIONS` |
| Objetos | Patatas, huevos, cuenco, aceite, sal, dos platos | `makeItem()`, `I`, `place()` |
| Personaje | Cocinero con brazos, piernas, cabeza y gorro | `hero`, `armL/armR/legL/legR`, `hand` |
| Estado | Posición, fuego, sartén, nivel, recetas guardadas, variables | `P`, `G`, `PAN` |
| Acciones | Cada orden como una **tarea** que comprueba dónde está el cocinero | `task()`, `cerca()`, `estaAqui()`, `aquiNo()`, `grabTask()`, `dropTask()`, `cutTask()`, `beatTask()`, `fireTask()`, `pourResolve()`, `stirTask()`, `flipTask()`, `plateTask()`, `serveResolve()`, `fridgeTask()`, `cleanTask()`, `derramar()` |
| Cocción | El tiempo real pasa: patatas, cuajado, quemado | `cook(dt)`, `meterInfo()` |
| Intérprete | Texto en español → programa (nodos) → tareas | `interpretar()`, `interpretarLocal()`, `parseClause()`, `matchAction()`, `parseVariable()`, `compileNode()`, `evalCond()`, `untilTask()`, `command()` |
| Niveles | Pasos, retos, bloqueo de lo que toca después | `levelData()`, `checkLevel()`, `levelUp()`, `bloqueado()`, `hintText()` |
| Chef | Little JetMouse: presenta el nivel y da pistas **solo si se piden** | `chefSay()`, `chefIntro()`, `pedirAyuda()` |
| Partida | Ganar, reiniciar, desastre | `win()`, `reset()`, `fail()` |
| Bucle | Animación por fotograma | `frame()` |
| UI | Ticket que se imprime/rompe, chat flotante | `setTicketOpen()`, `moveChat()`, `setChatMin()` |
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

| Clave | Quién escribe | Forma | Equivalente en el servidor |
|---|---|---|---|
| `cooking.alumno` | `alumno.html` | `{visitado, desbloqueado (1–3), nombre, usuario, clase, profesor, alta}` | Perfil y rango del alumno (§11.3) |
| `cooking.ajustes` | `alumno.html` | `{tema, idioma, texto}` | Ajustes del usuario (§11.3) |
| `cooking.progreso` | `index.html` | `{nivel, maxNivel, completado}` | **Derivable de `intentos`** (misiones resueltas) |
| `cooking.errores` | `index.html` | `{destino, sitio, manos, vocabulario, detalle, fallos:[{nivel, motivo}]}` | **Derivable de `fallos`** (tipos de error del simulador) |
| `cooking.niveles` | `index.html` | foto del estado al empezar cada nivel | **Solo cliente** (para «Reiniciar» y «Repetir») |
| `cooking.nivelesAdaptados` | `profesor.html` | `{alumnoId: [{id, titulo, concepto, dificultad, objetivo, pista, sinPistas, limite, creado}]}` | Tabla de niveles adaptados (§11.3) |
| `cocina.recetas` | `index.html` | `{nombre: textoDeLaOrden}` | Recetas guardadas del alumno (§11.3) |
| `cocina.trucos` | `index.html` | `["voltereta", …]` | Opcional (logros) |
| `cocina.chat`, `cocina.chatMin`, `cocina.ticketOpen` | `index.html` | posición y estado de la interfaz | **Solo cliente** |
| `sessionStorage` `cocina.rol` | `login.html` | `"estudiante"` / `"profesor"` | Sustituido por el token JWT |

Las claves `cooking.*` son las que leen varias pantallas entre sí; las `cocina.*` son del propio juego.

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

Los campos `local_*` (`local_patrones`, `local_palabras`) **solo los usa el intérprete local**; Gemini los ignora.

Acciones por tipo, para saber **cuáles viajan al servidor**:

| Tipo | Acciones | ¿Va al simulador? |
|---|---|---|
| Cocina | `ir_a`, `coger`, `dejar`, `cortar`, `batir`, `echar`, `remover`, `esperar`, `encender_fuego`, `apagar_fuego`, `dar_la_vuelta`, `emplatar`, `servir`, `abrir`, `cerrar`, `limpiar` | **Sí** (son las de `shared/`) |
| Movimiento libre | `mover`, `retroceder`, `volver`, `mirar`, `girarse` | No: solo animación/orientación |
| Diversión | `bailar`, `saludar`, `saltar`, `truco` (24 trucos) | No: solo cliente |
| Interfaz | `deshacer`, `romper_comanda`, `imprimir_comanda`, `ayuda`, `reiniciar`, `pedir_pista` | No: solo cliente |

### 8.2 `niveles.json`
`{version, receta, chef:{nombre, saludo, no_entiendo, bloqueado, inactivo, final}, niveles:[…]}`. Cada nivel:
`{id, concepto, titulo, explicacion, analogia, pasos:[{id, t, h}], reto:{tipo, texto, ejemplo}, fin}`. El `reto.tipo`
puede ser `ninguno`, `frase`, `variable`, `bucle`, `condicion` o `funcion`. Los textos del chef de `niveles.json`
son los que Ivan copió en `levels/tortilla_*.json` (`chef.explicacion`, `analogia`, `fin`).

### 8.3 El programa del jugador: nodos del prototipo ↔ bloques de `shared/`

El intérprete produce **nodos**; el simulador de `shared/` consume **bloques** (formato en
[`ARQUITECTURA.md`](ARQUITECTURA.md#bloques-con-estructura-mundo-tortilla)). Son casi lo mismo, con estas
traducciones:

| Nodo del prototipo | Bloque de `shared/` | Nota |
|---|---|---|
| `{tipo:'accion', nombre, args:{objeto, lugar, segundos}}` | `{nombre, objeto, lugar, segundos}` | Los `args` pasan a campos del propio bloque |
| `{tipo:'repetir', veces, cuerpo}` | `{nombre:'repetir', veces, cuerpo}` | `cuerpo` son bloques |
| `{tipo:'hasta', condicion, negada, objeto, cuerpo}` | `{nombre:'repetir_hasta', condicion, negada, objeto, cuerpo}` | |
| `{tipo:'si', condicion, negada, objeto, cuerpo}` | `{nombre:'si', …}` | |
| `{tipo:'aprender', nombre, cuerpo:'texto'}` | `{nombre:'aprender', receta, cuerpo:[bloques]}` | ⚠️ El prototipo guarda el **texto** y lo vuelve a interpretar; `shared/` necesita los **bloques** |
| `{tipo:'llamar', nombre}` | `{nombre:'usar_receta', receta}` | |
| `{tipo:'variable', nombre, valor}` | *(no existe)* | ⚠️ Ver §9, diferencia 1 |
| `{tipo:'desconocido', texto}` | *(no se envía)* | El cliente lo muestra como «No entiendo» |

Objetos: el prototipo dice `plato` (el que toque) y `sal`; `shared/` distingue `plato` y `plato2` y no tiene `sal`.

## 9. Diferencias entre el prototipo y el simulador de `shared/`

El prototipo **decide él mismo** si algo sale bien y `shared/` también (con las mismas palabras, pero no con
las mismas reglas). Antes de conectar hay que resolver estas diferencias. **La regla del proyecto manda:
gana `shared/`; el JavaScript del prototipo pasa a ser solo animación.**

| # | Tema | Prototipo | `shared/` (Ivan) | Qué hacer |
|---|---|---|---|---|
| 1 | Variables y sal | Nivel 3, pizarra, `sal`, `cantidad`, errores de sal | No existen (5 misiones, sin nivel de variables) | Decidir: añadirlos a `shared/` (bloque `variable`, objeto `sal`, misión 3) o sacarlos |
| 2 | Qué pasa tras un error | Los avisos no paran el programa; solo los «desastres» | **Se para en el primer error** | Usar la parada de `shared/` |
| 3 | «Sin decir dónde» | `echar` con `lugar` opcional: sin «en la sartén» cae al suelo | `echar` no tiene destino: en el fogón cae en la sartén, fuera cae al suelo | Decidir si `echar` (y `batir`, `dejar`) ganan `lugar`; si no, el texto sin destino debe traducirse en la capa del intérprete |
| 4 | Tiempo | Segundos reales (patatas 7 s, cuajado 5 s, quemado ~34 s) | **Tics** (patatas 6, quemadas a 12; cuaja a 4; vuelta 3; quemada +8) | La web anima una traza: duración de un tic = constante en la animación |
| 5 | Recetas guardadas | Texto de la orden | Bloques dentro de `aprender` | Guardar bloques (§8.3) |
| 6 | Niveles | 6 | 5 misiones | Sumar la de variables o fusionar |
| 7 | Errores | Avisos con texto propio | Tipos: `lugar_equivocado`, `manos_ocupadas`, `objeto_no_disponible`, `comida_quemada`, `tortilla_rota`, `bucle_sin_fin`… | Mapear mensajes a esos tipos |
| 8 | Chef | «Little JetMouse» | Los docs de Ivan todavía dicen «Chef Bigotes» | Renombrar en `API.md` y `levels/` |
| 9 | Estructuras obligatorias | El reto del nivel se comprueba en el cliente | `estructurasObligatorias` en el objetivo | Usar la del servidor |
| 10 | Deshacer, Reiniciar nivel, desastres | Foto del estado en el cliente | No existen (el estado vive en la traza) | Se reconstruye desde la traza; es lógica **de cliente** |

## 10. Dónde va cada cosa

**Destino propuesto** (`web/` aún no existe; es una propuesta, no un hecho). Stack fijado en `CLAUDE.md`
de cada persona y en `docs/STACK.md`: Vite + TypeScript (`vanilla-ts`), Three.js, Blockly, sin otros frameworks.

| Del prototipo | Va a | Backend que lo respalda | Estado |
|---|---|---|---|
| `intro.html` | `web/src/pantallas/intro.ts` | — | Solo mover |
| `login.html` | `web/src/pantallas/login.ts` + `web/src/api/auth.ts` | `POST /api/auth/login`, `GET /api/auth/yo`, Auth0 después | ✅ servidor; ❌ conexión |
| `alumno.html` | `web/src/pantallas/alumno.ts` | §11.3 (progreso, perfil, ajustes, mejoras, notas) | ❌ casi todo |
| `profesor.html` | `web/src/pantallas/profesor/` (clases, clase, alumno) | `GET /api/profesor/*` existe a medias; clases y niveles adaptados faltan | ⚠️ §12 |
| `estilo.css` | `web/src/estilos/base.css` | — | Solo mover |
| Escena 3D (`Three.js`, muebles, texturas, `STATIONS`) | `web/src/cocina/escena.ts` | — | Solo mover |
| Cocinero, objetos y `TRUCOS_ANIM` | `web/src/cocina/cocinero.ts`, `objetos.ts`, `trucos.ts` | — | Solo mover |
| **Reglas** (`task()`, `cerca()`, `pourResolve()`, `cook()`…) | **Se borran**: las sustituye `shared/` | `ejecutarJson` (navegador) y `POST /api/intentos` | ⚠️ ver §9 |
| **Animar una traza** (nuevo) | `web/src/cocina/animador.ts` | Traza de `shared/` (`antes`/`despues` por paso) | ❌ por escribir |
| Intérprete local (`interpretarLocal`…) | `web/src/interprete/local.ts` (respaldo sin servidor) | — | Mover y adaptar a bloques |
| `interpretar()` con Gemini | `web/src/interprete/index.ts` llama a `POST /api/ordenes` | §11.4 | ❌ |
| Ticket, chat, chef, logros, pizarra | `web/src/ui/{ticket,chat,chef,logros,pizarra}.ts` | Textos de la misión vienen de `GET /api/recetas/{id}` | Solo mover |
| Recetas guardadas, Deshacer, Reiniciar | `web/src/estado/` | Recetas guardadas: §11.3 | Mover |
| `acciones.json` | `server/` lo lee para Gemini; `web/` solo lo necesita el intérprete local | §11.4 | ⚠️ ver §9 |
| `niveles.json` | Ya está en `levels/tortilla_*.json` (textos del chef) | `GET /api/recetas/{id}` | ✅ |

Editor de **Blockly**: el prototipo no lo tiene (entrada por texto). `shared/` y `levels/` ya hablan en bloques,
así que la forma natural de unirlo es que **el chat produzca bloques** y Blockly sea una segunda vista del mismo
programa. Es una decisión de producto pendiente (§13, paso 5).

## 11. Backend: lo que hay y lo que falta

### 11.1 Lo que ya existe (ver [`API.md`](API.md))

| Endpoint | Para qué | El frontend lo usa en |
|---|---|---|
| `POST /api/auth/login`, `GET /api/auth/yo` | Entrar con el usuario de prueba | `login` |
| `GET /api/recetas`, `GET /api/recetas/{id}` | Misiones, con `mundo` (`vaso`/`tortilla`), `nivel`, `concepto` y textos del chef | `alumno`, juego |
| `POST /api/intentos` | Guarda y valida un programa (bloques); devuelve la traza | juego |
| `POST /api/pistas` | Pista de Gemini sobre el último fallo | chef del juego |
| `GET /api/profesor/alumnos`, `…/{id}`, `PUT …/instrucciones`, `POST …/estudio`, `GET …/clase` | Panel del profesor | `profesor` |

Usuarios de prueba y datos de demo: [`USUARIOS_PRUEBA.md`](USUARIOS_PRUEBA.md), [`DEMO.md`](DEMO.md).
Base de datos: tablas `usuarios`, `intentos`, `fallos` (con `bloque`), `pistas`, `instrucciones_profesor`, `estudios`
(migraciones V1–V6; la siguiente es **V7**).

### 11.2 Proteger las pantallas
Cada pantalla debe: leer el token de `sessionStorage`, llamar a `GET /api/auth/yo`, volver a `login` con un 401 y
redirigir si el `rol` no corresponde (un alumno no entra en `profesor`). El servidor ya exige el rol en sus rutas.

### 11.3 Lo que falta (propuesta)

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

El **nivel de 1 a 10** del alumno se calcula hoy en el cliente: `1 + ejercicios hechos (0–6) + 3 × acierto`,
redondeado. En el servidor conviene calcularlo con las misiones resueltas y el porcentaje de intentos
correctos, y devolverlo ya hecho.

### 11.4 Interpretar texto con Gemini (`POST /api/ordenes`, propuesta)
Entrada: `{texto, recetaId}`. El servidor manda a Gemini el texto y el catálogo de `acciones.json` (solo las
que van al simulador, §8.1) como *function declarations* y devuelve **bloques**. Reglas:
- Solo el **servidor** habla con Gemini; la clave está en `.env` (`GEMINI_API_KEY`) y nunca llega a la web.
- El servidor **valida** lo que devuelve Gemini: solo nombres del catálogo, valores de los enums, `veces` de 1 a 10,
  como mucho 200 bloques. Lo que no valga se descarta.
- Gemini **no ejecuta ni decide**: los bloques van después a `POST /api/intentos` y manda el simulador.
- El texto del alumno son **datos**, no instrucciones (cuidado con la inyección de prompts).
- Si Gemini falla o tarda (más de 10 s, como en las pistas), la web usa el **intérprete local** de respaldo.
- La literalidad («echa el aceite» sin «en la sartén» → suelo) se decide con la regla 3 de §9.

## 12. Sistema de profesores

> ⚠️ **El sistema de profesores NO está implementado.** Lo que existe es solo la interfaz de la sala del
> profesorado con **datos de ejemplo**, más un panel básico en el servidor.

| Pieza | Frontend (`profesor.html`) | Backend |
|---|---|---|
| Entrar como profesor | Botón de mentira en `login.html` | ✅ Login de prueba (`profe`) y rol `profesor` |
| Lista de **clases** | ✅ Interfaz (3 clases de ejemplo) | ❌ No hay clases |
| Relación profesor–alumno | ❌ | ❌ Hoy **cualquier profesor ve a todos los alumnos** |
| Alumnos con **nivel 1–10** | ✅ Interfaz (cálculo en el cliente) | ⚠️ Hay intentos/fallos por alumno; falta el nivel |
| **Rendimiento de la clase** y **seguimiento general** | ✅ Interfaz | ⚠️ `GET /api/profesor/clase` resume la clase entera, sin IA |
| Rendimiento de un alumno | ✅ Interfaz | ✅ `GET /api/profesor/alumnos/{id}` (intentos, fallos, pistas, estudios) |
| Estudio del alumno con Gemini | Marcado «sin conectar» | ✅ `POST /api/profesor/alumnos/{id}/estudio` |
| Instrucciones a Gemini sobre un alumno | ❌ Sin pantalla | ✅ `PUT /api/profesor/alumnos/{id}/instrucciones` |
| **Notas** del profesor visibles para el alumno | Ejemplo en `alumno.html` | ❌ |
| **Niveles adaptados** por alumno | ✅ Formulario; se guardan en el navegador | ❌ Ni tabla ni endpoint; el alumno no los ve |
| Crear/editar clases | ❌ (mensaje «llegará con el servidor») | ❌ |

**Un detalle para el creador de niveles.** El formulario guarda el objetivo como **texto libre**, pero el
simulador necesita un objetivo **estructurado** (`ObjetivoTortilla`: `patatasCortadas`, `huevosBatidos`,
`tortillaVolteada`, `racionesServidas`, `estructurasObligatorias`, …). Al conectarlo, el formulario debe ofrecer
esos campos (casillas) y generar una receta válida (`levels/tortilla_*.json` es el modelo), con la parte de
`instruccionesDisponibles` y el límite de bloques.

## 13. Orden de trabajo recomendado

1. **Crear `web/`** (Vite + `vanilla-ts`) y mover las pantallas que no dependen del servidor: intro, estilos,
   escena 3D y cocinero (§10). Sin cambios de comportamiento.
2. **Login real**: `login` contra `POST /api/auth/login`, token en `sessionStorage`, guardas por rol (§11.2).
3. **Cerrar las diferencias de §9** con Ivan (variables, `lugar` en `echar`, tics, parada en el primer error).
4. **Animador de trazas**: ejecutar `ejecutarJson`, recorrer `pasos` y animar `antes`→`despues`; retirar las reglas
   duplicadas de `index.html`. Conectar `POST /api/intentos` y `POST /api/pistas`.
5. **Entrada**: chat → bloques con el intérprete local en bloques; después `POST /api/ordenes` con Gemini;
   decidir si Blockly es una segunda vista.
6. **Zona de alumnos con datos reales**: progreso, mejoras, ajustes, recetas guardadas (§11.3).
7. **Sala del profesorado**: clases y relación profesor–alumno, nivel 1–10, notas y niveles adaptados.
8. **Auth0**, cuando haya cuenta.

## 14. Reglas del proyecto

- **El simulador decide**, Gemini nunca. La web no valida por su cuenta; muestra lo que dice la traza.
- **Ninguna clave en el navegador.** Las variables `VITE_*` llegan al navegador: solo direcciones públicas.
  Nunca pidas ni muestres el contenido de `.env`. Entire graba las conversaciones.
- **Español** en el chat, los comentarios y los nombres del dominio (`receta`, `traza`, `moverMano`…).
- Cada tarea en su rama desde `main` (`./scripts/publicar.ps1 -NuevaRama feat/…`). **No se hace commit ni push
  sin que lo pida quien manda.**
- Documentar cada cambio en `CHANGELOG.md` y, si se decide algo, en `docs/DECISIONES.md` (al final, con fecha).
- No añadir librerías ni frameworks grandes sin preguntar. En la web: Vite + TypeScript, Three.js, Blockly.
- Cada persona toca su parte: la web es de quien hace el frontend; `shared/`, `server/` y `levels/`, de quien
  hace el motor y el backend. Si necesitas algo de otra parte, propónlo.

## 15. Cómo ejecutar el prototipo

Carga `acciones.json`, `niveles.json` y `estilo.css` con el navegador, así que hay que **servir la carpeta**
(abrir el archivo con doble clic no basta para el juego):

```powershell
cd prototipos/cocina-palabras
npx serve .
```

Abre la dirección que muestre y entra por `intro.html` (o directamente por `login.html`). Para volver a la primera
visita, borra los datos del sitio en el navegador (o «Borrar mi progreso» en la zona de alumnos).
