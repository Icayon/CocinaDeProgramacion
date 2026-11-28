# Guion de la demo

Unos 8–10 minutos. La idea que hay que transmitir: **el robot hace exactamente lo que le dices**, el
**simulador** decide si el alumno acierta y la **IA** solo ayuda (al alumno con pistas, al profesor a decidir).

## Usuarios

| Usuario | Contraseña | Papel en la demo |
|---|---|---|
| `profe` | `Cocina-Profe-2026` | Profe Marta: ve la clase, da instrucciones a la IA y pide estudios |
| `ana` | `Cocina-Alumno-2026` | Falló mucho por **precondiciones** y acabó resolviendo; en la tortilla llega a condiciones |
| `luis` | `Cocina-Alumno-2026` | Va bien: ha resuelto las dos recetas del vaso y las 5 misiones de la tortilla |
| `sara` | `Cocina-Alumno-2026` | Resolvió la primera y está **atascada en `medir_200ml`** (y en la misión de bucles): es la que se usa en directo |

Más detalles en [`USUARIOS_PRUEBA.md`](USUARIOS_PRUEBA.md).

## Preparar los datos (antes de cada presentación)

1. En el `.env`: `LOGIN_PRUEBA_ACTIVO=true` y `DATOS_DEMO=true`.
2. Desde la raíz del repositorio:
   ```powershell
   ./gradlew :server:recargarDemo
   ```
   Borra **intentos, fallos, pistas, estudios e instrucciones del profesor** (los de la demo anterior y los de
   cualquier prueba) y vuelve a cargar la historia con fechas de los últimos 4 días. **Nunca borra usuarios.**
   Al terminar escribe cuántas filas ha borrado de cada tabla y `Demo cargada: 45 intentos, 30 fallos y 13 pistas.`
   Se puede lanzar con el servidor encendido. Sin las dos variables a `true` se niega y no borra nada.
3. Arranca el servidor (configuración «Servidor» o `./gradlew :server:run`). En el log debe salir
   `Datos de demo: ya estaban cargados, no se toca nada.`
   (Con `DATOS_DEMO=true`, un servidor sobre una base de datos sin la demo la carga solo al arrancar.)
4. Si quieres ensayar o comprobar que Gemini responde, hazlo **antes** del paso 2: la recarga borra todo lo
   que hayas probado y deja la historia limpia.
5. Ten abiertas dos ventanas: la del profesor (`profe`) y la de la alumna (`sara`). Si la web aún no está,
   todo se puede hacer desde `server/requests.http`: el bloque **«Demo en directo»** tiene los pasos de sara.

Lo que dejan cargado los datos de demo (sin Gemini ni estudios: todo predefinido):

- `verter_200ml`: los tres alumnos empiezan con el programa inicial y fallan **en el mismo paso**
  (paso 3, inclinan el vaso antes de llegar a la cazuela → agua derramada). Ana arrastra el vaso, lo suelta desde
  arriba y lo inclina sin cogerlo (6 fallos, 3 pistas de nivel 1, 2 y 3) y lo resuelve. Los tres la resuelven.
- `medir_200ml` (vaso de 300 ml, hay que esperar 4 s): luis falla una vez y la resuelve; sara prueba con 5, 3,
  6, 5 y 3 segundos, recibe 3 pistas y no la resuelve.
- **La cocina de la tortilla** (ayer, de 12:00 a 12:46), las 5 misiones `tortilla_1_secuencia` … `tortilla_5_funciones`:
  - **Bucles**: los tres empiezan con el programa inicial (`repetir 6 { remover }`) y **queman las patatas en el
    mismo bloque** (6.1): 5 veces entre los tres. ana prueba `repetir 3` (salen bien, pero la misión pide
    «repetir hasta») y lo resuelve; luis lo resuelve; sara se queda atascada (se le queman con 8 vueltas y luego
    se le quedan crudas con 2).
  - Secuencia y programa: los resuelven los tres. Condiciones: ana y luis (luis prueba un «si» sin esperar).
    Funciones: solo luis, que primero sirve las dos raciones a mano.

## Guion

### 1. El problema (1 min) — sin pantalla o con la cocina en reposo

> «Un ordenador no entiende "echa 200 ml de agua". Hay que decirle cada movimiento. Aquí el alumno enseña
> a un robot cocinero, y el robot hace **exactamente** lo que le dice: ni más, ni menos.»

### 2. La alumna se equivoca (2 min) — ventana de **sara**

- Sara abre `medir_200ml` («Mide justo 200 ml con un vaso de 300 ml»). El programa empieza con un error a propósito.
- Lo ejecuta: el robot coge el vaso, lo lleva a la cazuela, lo inclina y **espera 5 segundos**. La cazuela acaba con
  **250 ml**: «La cazuela tiene 250 ml y debía tener 200 ml.»
  (`requests.http` → «Demo en directo» pasos 1 y 2.)

> «El error es sutil: el programa es casi correcto. No lo ha decidido una IA: lo ha calculado el simulador, que es
> el mismo código en el navegador y en el servidor. Si cae agua 50 ml por segundo, ¿cuántos segundos hacen falta?»

### 3. Lo que ve el profesor (2 min) — ventana de **profe**

- **Resumen de la clase** (`GET /api/profesor/clase`, sin IA):
  - `verter_200ml`: 3 de 3 la resuelven, pero **los 3 fallaron en el mismo paso** (paso 3, agua derramada).
  - `medir_200ml`: 2 alumnos la intentan, 1 la resuelve; el fallo más repetido es medir mal.
  - `tortilla_3_bucles`: **los 3 queman las patatas en el bloque 6.1** (el `remover` dentro de `repetir 6
    veces`). Con bucles el número de paso cambia según las vueltas; por eso el panel agrupa por bloque.

  > «Esto es lo que un profesor no ve en una clase de 25: que todos tropiezan en el mismo sitio. Mañana puede
  > empezar la clase por ahí.»
- **Lista de alumnos**: Ana con muchos fallos pero resuelta, Luis al día, Sara atascada.
- **Detalle de Ana**: los fallos por precondiciones (arrastrar el vaso, soltarlo desde arriba) y las pistas que
  recibió, cada vez más directas. Se puede **repetir la animación** de cualquier intento: la traza está guardada.

### 4. El profesor guía a la IA (1 min) — ventana de **profe**

- En Sara: instrucción para Gemini, p. ej. «Le ayudan las cuentas: pregúntale cuántos ml caen en cada segundo.»
  (paso 3 del bloque).

> «El profesor no deja la enseñanza en manos de la IA: le dice cómo tiene que hablar con cada alumno.»

### 5. La pista (1 min) — ventana de **sara**

- Sara pide una pista (paso 4). Como lleva muchos fallos, la pista es de **nivel 3** (le dice qué paso revisar) y
  tiene en cuenta la instrucción del profesor. **Nunca da la solución**: si Gemini nombrara 3 instrucciones o más,
  el servidor la descarta y usa una pista predefinida.
- Sara cambia a 4 segundos y lo resuelve (paso 5): 200 ml.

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
