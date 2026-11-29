# Prototipo: Cooking Code

> Guía completa para unirlo con `web/` y el servidor (qué hay, qué falta y dónde va cada cosa):
> [`docs/FRONTEND.md`](../../docs/FRONTEND.md). El **sistema de profesores no está implementado**: la sala del
> profesorado es solo interfaz con datos de ejemplo.

Prototipo independiente (un solo HTML con Three.js desde CDN, sin compilar) para probar otra forma
de enseñar a programar: el alumno **escribe órdenes en español** y un cocinero 3D las ejecuta para
hacer una tortilla de patatas. No usa `web/`, `shared/` ni `server/`; sirve para probar ideas antes de
pasarlas al proyecto principal.

## Cómo abrirlo

Carga `acciones.json` y `niveles.json` con `fetch`, así que hay que servir la carpeta (abriendo el
archivo con doble clic el navegador bloquea la carga):

```powershell
cd prototipos/cocina-palabras
npx serve .
```

y abrir la dirección que muestre (por ejemplo http://localhost:3000). Para empezar por la intro, abrir `intro.html`.

**Intro** (`intro.html`): fondo casi negro, «Hello World» durante 2 s, después el saludo en 30 idiomas en 3 s
(el catalán, el primero), el logo de JetBrains que aparece y se difumina, y el fondo se funde con el color de la
siguiente pantalla antes de pasar a ella. Se puede saltar con el botón, un clic, Intro o Escape. La siguiente
pantalla está en la constante `SIGUIENTE`: el login temporal. El logo es una
versión dibujada y se puede cambiar por el SVG oficial.

**Login temporal** (`login.html`): fondo oscuro como la intro, «Auth0» arriba y dos botones, «Entrar como estudiante» y «Entrar como
profesor». No pide usuario ni contraseña; guarda el papel elegido en `sessionStorage` (`cocina.rol`) para las salas.
Los destinos están en `DESTINOS`: de momento el estudiante va al juego y la sala del profesor avisa de que está en
construcción. Se sustituirá por el login real de Auth0.

## Qué enseña

Seis niveles, uno por concepto, siguiendo la receta (`niveles.json`):

| Nivel | Concepto | Parte de la receta | Reto |
|---|---|---|---|
| 1 | Secuencia | tres partes: patatas (te dice qué hacer), huevos (solo dónde ir) y cocción: fuego y aceite (solo el objetivo) | dar las órdenes en orden, paso a paso: dejar la patata en la encimera, coger el cuchillo, cortar, soltar el cuchillo… |
| 2 | Programa | llevar la sal al fogón | 3 órdenes en un solo mensaje |
| 3 | Variables | apuntar «pizcas = 2» y echar la sal en la sartén | crear una variable y usarla: «echa pizcas de sal en la sartén» |
| 4 | Bucles | freír las patatas | con la espátula en la mano, «remueve las patatas 3 veces» o «espera hasta que estén doradas» |
| 5 | Condiciones | añadir el huevo y darle la vuelta | con la espátula en la mano, «si la tortilla está cuajada, dale la vuelta a la tortilla» |
| 6 | Funciones | apagar el fuego y servir una ración a Ana y otra a Luis | pulsar «Guardar» en la orden de Ana y reutilizarla para Luis |

Un chef rata, **Little JetMouse** (gorro con los colores de JetBrains y «JB_» en la cinta), explica
cada concepto con la analogía de la cocina, da pistas («pista», que también dicen dónde está el
cocinero) y avisa si se intenta algo de un nivel posterior.

La comanda baja desde arriba; la badge roja «ROMPER» (o tocarla) la arranca y queda un trocito con
«IMPRIMIR COMANDA» para volver a sacarla.

### Variables

Desde el nivel 3 se pueden apuntar variables (ya no hay pizarra en la pared; se ven en la conversación): «pizcas = 2», «crea la
variable vueltas con 3» o «guarda 5 en tiempo». Luego el nombre sirve donde iría el número:
«echa pizcas de sal en la sartén», «remueve las patatas vueltas veces», «espera tiempo». Antes del
nivel 3 el cocinero dice que todavía no sabe apuntar datos con nombre.

### Desastres

Algunos errores no tienen arreglo y sale una pantalla de fallo con **Reiniciar el nivel** (vuelve al
principio del nivel) o **Deshacer el último paso**: huevos cascados o huevo batido tirado (no hay
más), echar la sal sin decir cuánta (vacía el salero) o más de 3 pizcas, dejar el plato con su
ración en el suelo y dejar que la tortilla se queme.

### Un cocinero literal

El cocinero hace exactamente lo que se le dice, **donde está** y **con el detalle que se le da**: no
camina solo hasta el sitio y, si la orden no dice qué o dónde, no lo adivina. Para coger los huevos
hay que decirle «ve a la nevera», «abre la nevera», «coge los huevos»…

- Sin decir dónde: «echa el aceite» lo tira al suelo (hay que decir «en la sartén»), «bate los
  huevos» los casca sobre la encimera (hay que decir «en el cuenco») y «deja el plato» lo deja en el
  suelo (hay que decir «en la mesa»).
- Sin decir qué: «remueve» remueve el aire, «enciende» pregunta qué, y «dale la vuelta» hace que el
  cocinero se gire él (hay que decir «dale la vuelta a la tortilla»).

Si falta un paso, lo dice y el chef explica qué falta:

- Lejos del sitio: «Aquí no hay huevos.», «Aquí no está la sartén.», «Aquí no está la tabla de cortar.»
- Con las manos ocupadas no coge otra cosa: «Tengo las manos ocupadas con el aceite. Primero déjalo.»
- Lo que cae al suelo se ve: el aceite y la sal dejan un charco («limpia el suelo» lo quita) y las
  patatas se pueden recoger.
- La **nevera se queda abierta** hasta que se cierra («ciérrala»); si se olvida, el chef avisa. Cerrarla es un paso del nivel 1.
- «cógelo» coge lo único que haya allí (si hay varias cosas, pregunta cuál); «vuelve» regresa al
  sitio anterior.
- No entiende «ahí» ni «llevar»: pide el sitio o los pasos («ve a la mesa» y «déjalo»).

### Funciones sin escribir código

Cuando una orden sale bien aparece **Guardar** a su lado. Hasta el nivel de funciones (el 6) sale en
gris con un candado y, si se pulsa, el chef dice cuándo se desbloquea. Al pulsarlo se le pone un nombre y pasa a
«Mis recetas», debajo de la conversación: un botón que repite todas sus instrucciones de golpe (y
también se puede escribir su nombre). Así una función se aprende haciendo: primero haces algo, luego
lo guardas y lo vuelves a usar. Las recetas se guardan en el navegador entre partidas. Escribir
«aprende nombre: órdenes» sigue funcionando para quien lo prefiera.

### Deshacer

**↶ Deshacer** (o Ctrl+Z, o escribir «deshaz») vuelve a como estaba la cocina antes de la última
orden: posición, objetos, sartén, fuego, pasos hechos y nivel. Guarda hasta 30 órdenes hacia atrás;
las deshechas se ven tachadas en la conversación.

### Trucos

24 animaciones graciosas que se piden escribiendo: voltereta, paso lunar («moonwalk»), baile del
pollo, robot, desmayo, peonza, flexiones, estornudo que vuela el gorro, helicóptero, gusano, ninja,
guitarra, beso de chef italiano, gorro volador, pingüino, cabeza giratoria, tiritona, saltos de
tijera, reverencia, tropezón, siesta, culturista, cohete y berrinche. «Hazme reír» elige uno que aún
no se haya visto. Hay logros por hacer 5, 12 y los 24. La lista está en `acciones.json` (`trucos`)
y cada animación en `TRUCOS_ANIM` de `index.html`.

## Archivos

| Archivo | Contenido |
|---|---|
| `intro.html` | Intro: «Hello World», 30 idiomas (el catalán primero), logo y fundido hacia la siguiente pantalla |
| `estilo.css` | Estilo minimalista compartido por la zona de alumnos y la sala del profesorado (tokens, tarjetas, botones, cajas 2D) |
| `profesor.html` | Sala del profesorado (datos de ejemplo): clases, seguimiento general, alumnos con nivel 1–10 y niveles adaptados |
| `login.html` | Login temporal: marca «Auth0» arriba y botones de estudiante y profesor |
| `index.html` | Juego: escena 3D, ticket de comanda, chat, chef, logros e intérprete |
| `acciones.json` | Todo lo que sabe hacer el cocinero: acciones, vocabulario, condiciones y estructuras (bucles, condiciones, funciones) |
| `niveles.json` | Los 5 niveles: pasos, reto, explicación y textos del chef |
| `cuarto.html` | Primera prueba: mover un personaje por una habitación con palabras |
| `HISTORIAL.md` | Qué se pidió y qué se hizo en cada vuelta, con su commit |

## Preparado para Gemini

Hoy el texto se interpreta en local con las palabras de `acciones.json`. Cada acción ya tiene
`nombre`, `descripcion` y `parametros` con el formato de una *function declaration* de Gemini, y el
intérprete produce una lista de nodos (`accion`, `repetir`, `hasta`, `si`, `aprender`, `llamar`).
Los trucos son la acción `truco` con el parámetro `animacion`, y deshacer es la acción `deshacer`.
Para conectarlo, la función `interpretar()` de `index.html` enviaría el texto y `acciones.json` a
Gemini (a través del servidor, nunca con la clave en el navegador) y devolvería esos mismos nodos.
