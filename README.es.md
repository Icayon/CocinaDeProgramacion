<p align="center">
  <img src="docs/img/banner.png" alt="Cooking Code: Little JetMouse, una rata chef con una cuchara, junto al título" width="100%">
</p>

<p align="center">
  <a href="https://devpost.com/software/cooking-code"><img alt="Devpost" src="https://img.shields.io/badge/Devpost-Cooking%20Code-003E54?logo=devpost&logoColor=white"></a>
  <a href="LICENSE"><img alt="Licencia: MIT" src="https://img.shields.io/badge/licencia-MIT-ffc93c"></a>
  <img alt="Kotlin Multiplatform" src="https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Ktor" src="https://img.shields.io/badge/Ktor-servidor-087CFA?logo=ktor&logoColor=white">
  <img alt="Three.js" src="https://img.shields.io/badge/Three.js-cocina%203D-000000?logo=threedotjs&logoColor=white">
  <img alt="Gemini API" src="https://img.shields.io/badge/Gemini-API-8E75B2?logo=googlegemini&logoColor=white">
  <img alt="Tiger Data" src="https://img.shields.io/badge/Tiger%20Data-TimescaleDB-FDB515?logo=timescale&logoColor=black">
</p>

<p align="center">
  <a href="README.md">English</a> · <b>Español</b>
</p>

---

> **Little JetMouse dice:** *«Cuenta la leyenda que alguien le dijo al robot "hierve agua". Hirvió la sartén. Vacía.
> Perfectamente. Bienvenido a la programación.»* 🐭

**Cooking Code** es una manera sencilla de aprender a programar: enseñas a un **robot cocinero muy literal** a hacer una
tortilla de patatas. Hace **exactamente** lo que le dices, no lo que quieres decir, y esa es la primera y más importante
lección sobre los ordenadores. Cuando eso encaja, la programación de verdad da mucho menos miedo.

Hecho en un fin de semana para un hackathon. 👉 **[Míralo en Devpost](https://devpost.com/software/cooking-code)**

## 🍳 ¿Por qué una cocina?

Porque una receta ya es un algoritmo, y en una cocina los errores **se ven**.

```text
Tú:      corta la patata
Robot:   Tengo las patatas en la mano: así no puedo cortarlas. Primero déjalas en la tabla.
Tú:      😤
Robot:   (ahí sigue, con una patata en la mano, tranquilísimo)
```

Una botella de aceite derramada, una tortilla quemada o la nevera abierta se recuerdan mucho mejor que
`Error: precondición no cumplida`. Se aprenden las **secuencias** cocinando, y cada error enseña *por qué* ha pasado.

> *«No es tonto. Es preciso. Hay una diferencia. …Casi siempre.»* — Little JetMouse

## ✨ Qué hace

**Para el alumno**
- 🗣️ **Hablas con el cocinero** con tus palabras: *«ve a la despensa y coge las patatas»*. Cada orden se convierte en
  bloques de programa, la ejecuta un simulador y se anima paso a paso en una cocina en 3D.
- 🧑‍🍳 **Rango *Pinche*, tres misiones con cada vez menos ayuda:** primero se te dice cada paso, luego solo los objetivos
  y al final solo *«cocina la tortilla»*, con todos los pasos ocultos.
- 🐭 **Little JetMouse solo ayuda cuando se lo pides.** Al fallar aparece una **«!»** en la rata; la pulsas y te explica
  qué ha salido mal y qué falta, **nunca la solución**.
- 🏆 Logros, trucos (sí, el cocinero hace volteretas) y un repaso de todas tus misiones escrito con IA, descargable en PDF.

**Para el profesor**
- 📊 Todos los intentos de cada alumno, con **repetición en 3D** de cada uno.
- 🔎 Un **estudio con IA** de cada alumno, escrito como lo haría un profesor: *«Ana falla al cortar la patata: siempre
  coge el cuchillo antes de dejar la patata»*, más lo que hace bien y una recomendación. Exportable a PDF.
- 🧪 **Misiones personalizadas con IA**, a partir de los fallos del alumno o descritas con tus palabras. Pide cambios,
  pruébala y publícala para un alumno.

## 🧠 Cómo funciona

La regla de oro: **el simulador decide, la IA solo explica.**

```mermaid
flowchart LR
    S["👩‍🎓 Alumno<br/>escribe una orden"] --> I["Intérprete<br/>texto → bloques"]
    I --> SimW["🧩 Simulador<br/>(Kotlin → JavaScript)"]
    SimW --> K["🍳 Cocina 3D<br/>Three.js"]
    I -- "intento" --> API["Servidor Ktor"]
    API --> SimS["🧩 El mismo simulador<br/>(Kotlin → JVM)"]
    API <--> DB[("🐯 Tiger Data<br/>Postgres + TimescaleDB")]
    API <--> G["✨ API de Gemini<br/>pistas · estudios · misiones"]
    T["🧑‍🏫 Profesor"] --> API
```

- **Un simulador, dos sitios.** Las reglas de la cocina se escriben una sola vez en **Kotlin Multiplatform** (`shared/`)
  y se compilan a **JavaScript** para el navegador (para animar) y a la **JVM** para el servidor (para validar). El
  navegador no puede hacer trampas, y los dos siempre coinciden.
- **Gemini nunca pone nota.** Escribe pistas, estudios, repasos y misiones, pero si un programa es correcto lo decide el
  simulador determinista. Todo texto para un alumno pasa por un filtro que rechaza lo que daría la solución, y las
  misiones hechas con IA solo se aceptan si su solución funciona de verdad en el simulador. Si Gemini falla, la
  aplicación usa contenido construido con los datos, así que nunca depende de la IA para funcionar.
- **Privacidad:** Gemini solo recibe datos agregados. Los nombres de los alumnos nunca se envían; los pone el servidor
  después.

> *«La IA escribe las palabras. El simulador decide las notas. Yo no escribo nada, soy una rata.»* — Little JetMouse

## 🛠️ Tecnología

| | |
|---|---|
| **Simulador** | Kotlin Multiplatform (JVM + JS), `kotlin.test` |
| **Servidor** | Kotlin, Ktor, kotlinx.serialization, Exposed, Flyway, HikariCP, JWT |
| **Base de datos** | Tiger Data (PostgreSQL + hypertables de TimescaleDB) |
| **IA** | API de Gemini con el Google GenAI SDK, con salida JSON estructurada |
| **Web** | TypeScript, Three.js, Vite |
| **Herramientas** | IntelliJ IDEA, Gradle, Entire (las sesiones de IA se guardan con sus commits) |

Todo el detalle en [docs/STACK.md](docs/STACK.md) y [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md).

## 🚀 Ejecutarlo en local

Necesitas **JDK 21**, **Node.js LTS**, una base de datos **PostgreSQL** (nosotros usamos [Tiger Data](https://www.tigerdata.com),
con su plan gratuito basta) y una **[clave de Gemini](https://aistudio.google.com/apikey)**.

```powershell
# 1. Configuración: copia la plantilla y rellena GEMINI_API_KEY, DATABASE_URL y JWT_SECRET (32 caracteres o más)
Copy-Item .env.example .env

# 2. Compila el simulador para el navegador
./gradlew :shared:jsBrowserProductionLibraryDistribution

# 3. Arranca el servidor (puerto 8081; crea las tablas la primera vez)
./gradlew :server:run

# 4. En otra terminal, arranca la web (puerto 5173)
cd web; npm install; npm run dev
```

Abre **http://localhost:5173** y entra con un usuario de prueba:

| Usuario | Contraseña | Papel |
|---|---|---|
| `ana`, `luis`, `sara` | `Cocina-Alumno-2026` | Alumno |
| `profe` | `Cocina-Profe-2026` | Profesor |

Con `DATOS_DEMO=true` en el `.env` se carga un historial de clase creíble para la demo ([docs/DEMO.md](docs/DEMO.md)).

> *«Si no arranca, mira el `.env`. Si sigue sin arrancar, vuelve a mirar el `.env`. He visto cosas.»*

## 🗂️ Estructura

```text
shared/   Kotlin Multiplatform: el simulador de la cocina, escrito una vez para navegador y servidor
server/   API en Ktor: intentos, pistas, panel del profesor, estudios y misiones con IA (Gemini), Tiger Data
web/      Vite + TypeScript + Three.js: intro, login, zona de alumnos, sala del profesorado y el juego en 3D
levels/   Las misiones, en JSON
docs/     Documentación: API, arquitectura, decisiones, guion de la demo…
```

## 🤝 Contribuir

Cooking Code es **open source** y nos encantaría que siguiera creciendo: misiones nuevas, los siguientes rangos
(*Cocinero* y *Chef*, con bucles, condiciones y funciones), traducciones, un cocinero mejor… Haz un fork, abre un issue o
manda un pull request.

- Las misiones nuevas son JSON en [`levels/`](levels): mira `pinche_1_patata.json` para ver el formato.
- La API está en [docs/API.md](docs/API.md) y las decisiones detrás de ella en [docs/DECISIONES.md](docs/DECISIONES.md).
- Antes de abrir un pull request, pasa `./gradlew :shared:jvmTest :server:test` y `npm run build` (en `web/`).

> **Las tres reglas de Little JetMouse para contribuir:** *1. Sé literal. 2. Di dónde. 3. Nunca dejes la nevera abierta.*

### Para el equipo

1. Sigue [docs/FLUJO_DE_TRABAJO.md](docs/FLUJO_DE_TRABAJO.md) y [docs/PARA_COMPANEROS.md](docs/PARA_COMPANEROS.md) para
   instalar todo y configurar Entire.
2. Sube los cambios con `./scripts/publicar.ps1 -Mensaje "Qué has hecho"` (comprueba secretos, hace commit, push y pull
   request) y apunta el cambio en [CHANGELOG.md](CHANGELOG.md).

| Documento | Contenido |
|---|---|
| [docs/STACK.md](docs/STACK.md) | Todo lo que se usa y para qué |
| [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) | Cómo encajan las piezas, simulador, base de datos |
| [docs/DECISIONES.md](docs/DECISIONES.md) | Por qué se eligió cada cosa |
| [docs/API.md](docs/API.md) | Contrato de la API: endpoints, qué enviar y qué devuelve |
| [docs/FRONTEND.md](docs/FRONTEND.md) | Guía del frontend: pantallas, datos y dónde va cada cosa |
| [docs/USUARIOS_PRUEBA.md](docs/USUARIOS_PRUEBA.md) | Usuarios y contraseñas de prueba |
| [docs/DEMO.md](docs/DEMO.md) | Guion de la demo y cómo preparar los datos |
| [docs/AGENTES.md](docs/AGENTES.md) | Tareas hechas con agentes de IA: qué se aceptó y qué se cambió |

## 👩‍🍳 El equipo

Hecho con ❤️, Kotlin y demasiado café por:

| | |
|---|---|
| **Ivan** | [@Icayon](https://github.com/Icayon) |
| **Eidur Prévost** | [@Jormungandr54](https://github.com/Jormungandr54) |
| **Whattss** | [@Whattss](https://github.com/Whattss) |

## 📄 Licencia

[MIT](LICENSE): úsalo, cámbialo, compártelo. Solo mantén los créditos. Little JetMouse insiste.

<p align="center">
  <img src="docs/img/little-jetmouse-avatar.svg" alt="Little JetMouse" width="90"><br>
  <sub>Ningún robot cocinero sufrió daños durante este proyecto. Varias patatas, sí.</sub>
</p>
