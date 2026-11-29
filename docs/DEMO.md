# Guion de la demo

Unos 8–10 minutos. La idea que hay que transmitir: **el cocinero hace exactamente lo que le dices**, el
**simulador** decide si el alumno acierta y la **IA** solo ayuda (al alumno con pistas, al profesor a decidir).

## Usuarios

| Usuario | Contraseña | Papel en la demo |
|---|---|---|
| `profe` | `Cocina-Profe-2026` | Profe Marta: ve la clase, da instrucciones a la IA y pide estudios |
| `ana` | `Cocina-Alumno-2026` | Falló mucho (cortar sin cuchillo, el huevo antes de tiempo, sin sal) y acabó resolviendo las tres misiones |
| `luis` | `Cocina-Alumno-2026` | Va bien: un fallo en la patata y otro al cocinar; ha resuelto las tres misiones de pinche |
| `sara` | `Cocina-Alumno-2026` | Resolvió la patata y está **atascada en `pinche_2_huevos`**: es la que se usa en directo |

Más detalles en [`USUARIOS_PRUEBA.md`](USUARIOS_PRUEBA.md).

## Preparar los datos (antes de cada presentación)

1. En el `.env`: `LOGIN_PRUEBA_ACTIVO=true` y `DATOS_DEMO=true`.
2. Desde la raíz del repositorio:
   ```powershell
   ./gradlew :server:recargarDemo
   ```
   Borra **intentos, fallos, pistas, estudios e instrucciones del profesor** (los de la demo anterior y los de
   cualquier prueba) y vuelve a cargar la historia con fechas de los últimos 3 días. **Nunca borra usuarios.**
   Al terminar escribe cuántas filas ha borrado de cada tabla y `Demo cargada: 22 intentos, 15 fallos y 8 pistas.`
   Se puede lanzar con el servidor encendido. Sin las dos variables a `true` se niega y no borra nada.
3. Arranca el servidor (configuración «Servidor» o `./gradlew :server:run`). En el log debe salir
   `Datos de demo: ya estaban cargados, no se toca nada.`
   (Con `DATOS_DEMO=true`, un servidor sobre una base de datos sin la demo la carga solo al arrancar.)
4. Si quieres ensayar o comprobar que Gemini responde, hazlo **antes** del paso 2: la recarga borra todo lo
   que hayas probado y deja la historia limpia.
5. Ten abiertas dos ventanas: la del profesor (`profe`) y la de la alumna (`sara`). Si la web aún no está,
   todo se puede hacer desde `server/requests.http`: el bloque **«Demo en directo»** tiene los pasos de sara.

Lo que dejan cargado los datos de demo (sin Gemini ni estudios: todo predefinido), en las tres misiones de
pinche de `levels/` (todas de **secuencia**, con el programa vacío al empezar):

- `pinche_1_patata` (hace 3 días): los tres alumnos fallan su primer intento **en el mismo paso** (bloque 4:
  intentan cortar con la patata aún en la mano). Ana además corta sin coger el cuchillo y luego se queda con el
  cuchillo en la mano (3 fallos, 2 pistas) y lo resuelve. Los tres la resuelven.
- `pinche_2_huevos` (hace 2 días y ayer): luis la resuelve a la primera y ana al segundo intento (batía con los
  huevos en la mano). Sara falla 5 veces, alternando **batir con los huevos en la mano** e intentar coger los
  huevos **con la nevera cerrada**; recibe 4 pistas (nivel 1, 1, 2 y 3) y no la resuelve.
- `pinche_3_cocinar` (ayer): luis y ana echan el huevo **antes de que se doren las patatas**; luis lo arregla
  al momento. Ana lo repite, luego se olvida de **la sal** (2 pistas) y al final lo resuelve.

## Guion

### 1. El problema (1 min) — sin pantalla o con la cocina en reposo

> «Un ordenador no entiende "bate los huevos". Hay que decirle cada paso. Aquí el alumno enseña
> a un cocinero muy literal, y el cocinero hace **exactamente** lo que le dice: ni más, ni menos.»

### 2. La alumna se equivoca (2 min) — ventana de **sara**

- Sara abre `pinche_2_huevos` («Batir los huevos»): la comanda solo dice qué conseguir, no cada paso.
- Ejecuta su programa: el cocinero va a la nevera, la abre, coge los huevos, la cierra, va a la encimera e intenta
  batir. Se para: «Tengo los huevos en la mano: así no puedo batirlos. Primero déjalos junto al cuenco.»
  (`requests.http` → «Demo en directo» pasos 1 y 2.)

> «El error es sutil: el programa es casi correcto. No lo ha decidido una IA: lo ha calculado el simulador, que es
> el mismo código en el navegador y en el servidor. Una persona suelta los huevos sin pensarlo; el cocinero no.»

### 3. Lo que ve el profesor (2 min) — ventana de **profe**

- **Resumen de la clase** (`GET /api/profesor/clase`, sin IA):
  - `pinche_1_patata`: 3 de 3 la resuelven, pero **los 3 fallaron en el mismo paso** (bloque 4, cortar con la
    patata en la mano).
  - `pinche_2_huevos`: 3 alumnos la intentan, 2 la resuelven; el fallo más repetido es batir con los huevos en la
    mano (2 alumnos).
  - `pinche_3_cocinar`: 2 alumnos la intentan y los 2 la resuelven; los dos echaron el huevo antes de tiempo.

  > «Esto es lo que un profesor no ve en una clase de 25: que todos tropiezan en el mismo sitio. Mañana puede
  > empezar la clase por ahí.»
- **Lista de alumnos**: Ana con muchos fallos pero resuelta, Luis al día, Sara atascada.
- **Detalle de Ana**: sus fallos (cortar con la patata en la mano o sin cuchillo, el huevo sin dorar las patatas, la
  tortilla sin sal) y las pistas que recibió, cada vez más directas. Se puede **repetir la
  animación** de cualquier intento: la traza está guardada.

### 4. El profesor guía a la IA (1 min) — ventana de **profe**

- En Sara: instrucción para Gemini, p. ej. «Le ayudan los ejemplos de casa: pregúntale qué hace
  ella con las manos antes de batir.» (paso 3 del bloque).

> «El profesor no deja la enseñanza en manos de la IA: le dice cómo tiene que hablar con cada alumno.»

### 5. La pista (1 min) — ventana de **sara**

- Sara pide una pista (paso 4). Como lleva muchos fallos, la pista es de **nivel 3** (le dice qué paso revisar) y
  tiene en cuenta la instrucción del profesor. **Nunca da la solución**: si Gemini nombrara 3 instrucciones o más,
  el servidor la descarta y usa una pista predefinida.
- Sara deja los huevos en la encimera antes de batir y lo resuelve (paso 5).

> «La pista hace pensar; no corrige el programa por ella.»

### 6. El estudio (1–2 min) — ventana de **profe**

- Pide el **estudio de Sara** con IA (paso 6). Gemini recibe **solo datos agregados** (fallos por tipo, paso,
  concepto y receta), nunca su nombre ni sus programas. Devuelve dificultades, fortalezas y **opciones** para el
  profesor («Podrías…»).

> «La IA ayuda al profesor a decidir; no decide por él.»

### 7. Cierre (30 s)

> «Simulador determinista para saber si está bien, IA para explicar y para resumir, y el profesor siempre al mando.
> Los datos viven en Tiger (TimescaleDB): cada intento es un evento en el tiempo.»

## Si algo falla

| Qué pasa | Qué hacer / decir |
|---|---|
| Gemini tarda o no responde | La pista sale igual (predefinida, `"origen": "predefinida"`) y el estudio también (`"origen": "datos"`): «La demo nunca se queda colgada.» |
| El resumen de clase sale vacío | No se ha cargado la demo: `./gradlew :server:recargarDemo` y recarga la página |
| Se ha ensayado antes y hay intentos de más | `./gradlew :server:recargarDemo` otra vez: deja la historia como al principio |
| `recargarDemo` se niega | Falta `LOGIN_PRUEBA_ACTIVO=true` o `DATOS_DEMO=true` en el `.env` |
| 401 en las peticiones | El token caduca a las 8 horas: vuelve a hacer el login |

**Después de presentar en un sitio público**: `DATOS_DEMO=false` y `LOGIN_PRUEBA_ACTIVO=false` (las contraseñas
de prueba son públicas).
