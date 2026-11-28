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
| 5 | Funciones | emplatar y servir | «aprende servir todo: emplata, apaga el fuego, sirve en la mesa» y luego «servir todo» |

Un chef rata (**Chef Bigotes**) explica cada concepto con la analogía de la cocina, da pistas
(«pista») y avisa si se intenta algo de un nivel posterior.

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
Para conectarlo, la función `interpretar()` de `index.html` enviaría el texto y `acciones.json` a
Gemini (a través del servidor, nunca con la clave en el navegador) y devolvería esos mismos nodos.
