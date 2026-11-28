# Prototipo: La Cocina que Escucha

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

y abrir la dirección que muestre (por ejemplo http://localhost:3000).

## Qué enseña

Cinco niveles, uno por concepto, siguiendo la receta (`niveles.json`):

| Nivel | Concepto | Parte de la receta | Reto |
|---|---|---|---|
| 1 | Secuencia | cortar patatas y batir huevos | dar las órdenes en orden |
| 2 | Programa | encender el fuego y echar aceite | 3 órdenes en un solo mensaje |
| 3 | Bucles | freír las patatas | «remueve 3 veces» o «espera hasta que estén doradas» |
| 4 | Condiciones | añadir el huevo y darle la vuelta | «si la tortilla está cuajada, dale la vuelta» |
| 5 | Funciones | apagar el fuego y servir una ración a Ana y otra a Luis | pulsar «Guardar» en la orden de Ana y reutilizarla para Luis |

Un chef rata (**Chef Bigotes**, con el logo de JetBrains en la barriga) explica cada concepto con la
analogía de la cocina, da pistas («pista», que también dicen dónde está el cocinero) y avisa si se
intenta algo de un nivel posterior.

### Un cocinero literal

El cocinero hace exactamente lo que se le dice y **donde está**: no camina solo hasta el sitio.
Para coger los huevos hay que decirle «ve a la nevera», «abre la nevera», «coge los huevos»…
Si falta un paso, lo dice y el chef explica qué falta:

- Lejos del sitio: «Aquí no hay huevos.», «Aquí no está la sartén.», «Aquí no está la tabla de cortar.»
- Con las manos ocupadas no coge otra cosa: «Tengo las manos ocupadas con el aceite. Primero déjalo.»
- Echar algo lejos del fogón lo tira **al suelo, donde está**: el aceite y el huevo dejan un charco
  («limpia el suelo» lo quita) y las patatas caen y se pueden recoger. El huevo perdido se recupera con Deshacer.
- La **nevera se queda abierta** hasta que se cierra («ciérrala»); si se olvida, el chef avisa. Cerrarla es un paso del nivel 1.
- «déjalo» lo deja en el mueble que tiene delante o en el suelo; «cógelo» coge lo único que haya
  allí (si hay varias cosas, pregunta cuál); «vuelve» regresa al sitio anterior.
- No entiende «ahí» ni «llevar»: pide el sitio o los pasos («ve a la mesa» y «déjalo»).

### Funciones sin escribir código

Cuando una orden sale bien aparece **Guardar** a su lado. Al pulsarlo se le pone un nombre y pasa a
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
