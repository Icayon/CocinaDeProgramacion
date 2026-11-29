<p align="center">
  <img src="docs/img/banner.png" alt="Cooking Code: Little JetMouse, a chef rat with a spoon, next to the title" width="100%">
</p>

<p align="center">
  <a href="https://cookingcode.icayon.dev/"><b>🍳 Try it now: cookingcode.icayon.dev</b></a>
</p>

<p align="center">
  <a href="https://cookingcode.icayon.dev/"><img alt="Live demo" src="https://img.shields.io/badge/live%20demo-cookingcode.icayon.dev-ff318c?logo=googlechrome&logoColor=white"></a>
  <a href="https://devpost.com/software/cooking-code"><img alt="Devpost" src="https://img.shields.io/badge/Devpost-Cooking%20Code-003E54?logo=devpost&logoColor=white"></a>
  <a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/badge/license-MIT-ffc93c"></a>
  <img alt="Kotlin Multiplatform" src="https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Ktor" src="https://img.shields.io/badge/Ktor-server-087CFA?logo=ktor&logoColor=white">
  <img alt="Three.js" src="https://img.shields.io/badge/Three.js-3D%20kitchen-000000?logo=threedotjs&logoColor=white">
  <img alt="Gemini API" src="https://img.shields.io/badge/Gemini-API-8E75B2?logo=googlegemini&logoColor=white">
  <img alt="Tiger Data" src="https://img.shields.io/badge/Tiger%20Data-TimescaleDB-FDB515?logo=timescale&logoColor=black">
</p>

<p align="center">
  <img src="docs/img/team.svg" alt="Cooked with love by Ivan, Eidur Prévost and Whattss" width="720">
</p>

<p align="center">
  🌍 The app speaks <b>English</b> · <b>Español</b> · <b>Català</b>
</p>

---

> **Little JetMouse says:** *"Legend has it someone once told the robot to 'boil some water'. It boiled the pan.
> Empty. Perfectly. Welcome to programming."* 🐭

**Cooking Code** is a simple way to learn to program: you teach a **very literal robot cook** to make an omelette.
It does **exactly** what you say, not what you mean, and that is the first and most important lesson about computers.
Once that idea clicks, real programming becomes a lot less scary.

Built in a weekend for a hackathon. 👉 **[Play it live](https://cookingcode.icayon.dev/)** · **[See it on Devpost](https://devpost.com/software/cooking-code)**

> *"Log in as `ana` with `Cocina-Alumno-2026` and tell me to cook. Go on. I'll wait. I'm a rat, I have time."* — Little JetMouse

## 🍳 Why a kitchen?

Because a recipe is already an algorithm, and a kitchen makes mistakes **visible**.

```text
You:     cut the potato
Robot:   I have the potatoes in my hand: I can't cut them like this. Put them on the board first.
You:     😤
Robot:   (stands there, holding a potato, perfectly calm)
```

A spilled bottle of oil, a burnt omelette or a fridge left open are remembered far better than
`Error: precondition failed`. Students learn **sequences** by cooking, and every mistake shows them *why* it happened.

> *"He's not stupid. He's precise. There's a difference. …Mostly."* — Little JetMouse

## ✨ What it does

**For students**
- 🗣️ **Talk to the cook** in plain language: *"go to the pantry and take the potatoes"*. Each order becomes program
  blocks, runs in a simulator and is animated step by step in a 3D kitchen.
- 🧑‍🍳 **Rank *Pinche*, three missions with less and less help:** first every step is spelled out, then only the goals,
  and finally just *"cook the omelette"*, with every step hidden.
- 🐭 **Little JetMouse helps only when you ask.** When you fail, a **"!"** appears on the rat; click it and it explains what
  went wrong and what's missing, **never the solution**.
- 🏆 Achievements, tricks (yes, the cook can do a somersault) and a review of all your missions written by AI,
  downloadable as a PDF.

**For teachers**
- 📊 Every attempt of every student, with a **3D replay** of each one.
- 🔎 An **AI study** of each student, written like a teacher would: *"Ana fails when cutting the potato: she always picks
  up the knife before putting the potato down"*, plus what she does well and one recommendation. Exportable to PDF.
- 🧪 **Personalised missions with AI**, from a student's mistakes or described in your own words. Ask for changes, try
  it, publish it for one student.

## 🧠 How it works

The golden rule: **the simulator decides, the AI only explains.**

<p align="center">
  <img src="docs/img/architecture.png" alt="Architecture: the browser interprets and animates with the simulator; the Ktor server validates with the same simulator, stores in Tiger Data and asks Gemini for texts" width="100%">
</p>

- **One simulator, two places.** The rules of the kitchen are written once in **Kotlin Multiplatform** (`shared/`) and
  compiled to **JavaScript** for the browser (to animate) and to the **JVM** for the server (to validate). The browser
  can't cheat, and both always agree.
- **Gemini never grades.** It writes hints, studies, reviews and missions, but whether a program is correct is decided by
  the deterministic simulator. Every text for a student goes through a filter that rejects anything that would give the
  solution, and AI-made missions are only accepted if their solution actually works in the simulator. If Gemini fails,
  the app falls back to content built from the data, so it never depends on the AI to work.
- **Privacy:** Gemini only receives aggregated data. Student names are never sent; the server adds them afterwards.

> *"The AI writes the words. The simulator decides the grades. I write nothing, I'm a rat."* — Little JetMouse

## 🛠️ Tech stack

| | |
|---|---|
| **Simulator** | Kotlin Multiplatform (JVM + JS), `kotlin.test` |
| **Server** | Kotlin, Ktor, kotlinx.serialization, Exposed, Flyway, HikariCP, JWT |
| **Database** | Tiger Data (PostgreSQL + TimescaleDB hypertables) |
| **AI** | Gemini API through the Google GenAI SDK, with structured JSON output |
| **Web** | TypeScript, Three.js, Vite |
| **Tools** | IntelliJ IDEA, Gradle, Entire (AI sessions saved with their commits) |

More detail (in Spanish): [docs/STACK.md](docs/STACK.md) and [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md).

## 🚀 Run it locally

You need **JDK 21**, **Node.js LTS**, a **PostgreSQL** database (we use [Tiger Data](https://www.tigerdata.com), its free
plan is enough) and a **[Gemini API key](https://aistudio.google.com/apikey)**.

```powershell
# 1. Settings: copy the template and fill in GEMINI_API_KEY, DATABASE_URL and JWT_SECRET (32+ characters)
Copy-Item .env.example .env

# 2. Build the simulator for the browser
./gradlew :shared:jsBrowserProductionLibraryDistribution

# 3. Start the server (port 8081; it creates the tables on first run)
./gradlew :server:run

# 4. In another terminal, start the web (port 5173)
cd web; npm install; npm run dev
```

Open **http://localhost:5173** and log in with a test user:

| User | Password | Role |
|---|---|---|
| `ana`, `luis`, `sara` | `Cocina-Alumno-2026` | Student |
| `profe` | `Cocina-Profe-2026` | Teacher |

Set `DATOS_DEMO=true` in `.env` to load a believable class history for the demo ([docs/DEMO.md](docs/DEMO.md)).

> *"If it doesn't start, check the `.env`. If it still doesn't start, check the `.env` again. I've seen things."*

## 🗂️ Project structure

```text
shared/   Kotlin Multiplatform: the kitchen simulator, written once for browser and server
server/   Ktor API: attempts, hints, teacher panel, AI studies and missions (Gemini), Tiger Data
web/      Vite + TypeScript + Three.js: intro, login, student zone, teacher room and the 3D game
levels/   The missions, in JSON
docs/     Documentation (in Spanish): API, architecture, decisions, demo script…
```

## 🤝 Contributing

Cooking Code is **open source** and we'd love it to keep growing: new missions, the next ranks (*Cocinero* and *Chef*,
with loops, conditions and functions), translations, a better cook… Fork it, open an issue or send a pull request.

- New missions are plain JSON in [`levels/`](levels): look at `pinche_1_patata.json` to see the format.
- The API is documented in [docs/API.md](docs/API.md) and the decisions behind it in [docs/DECISIONES.md](docs/DECISIONES.md).
- Please run `./gradlew :shared:jvmTest :server:test` and `npm run build` (in `web/`) before opening a pull request.

> **Little JetMouse's three rules for contributors:** *1. Be literal. 2. Say where. 3. Never leave the fridge open.*

<details>
<summary><b>📚 Team docs</b> (in Spanish)</summary>

| Doc | What's inside |
|---|---|
| [docs/STACK.md](docs/STACK.md) | Everything we use and why |
| [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) | How the pieces fit: simulator, server, database |
| [docs/DECISIONES.md](docs/DECISIONES.md) | Why each thing was chosen |
| [docs/API.md](docs/API.md) | API contract: endpoints, requests and responses |
| [docs/FRONTEND.md](docs/FRONTEND.md) | Frontend guide: screens, data and where things go |
| [docs/DEMO.md](docs/DEMO.md) | Demo script and how to prepare the data |
| [docs/AGENTES.md](docs/AGENTES.md) | Work done with AI agents: what was accepted and what was changed |
| [docs/FLUJO_DE_TRABAJO.md](docs/FLUJO_DE_TRABAJO.md) | Team workflow: `scripts/publicar.ps1` checks for secrets, commits, pushes and opens the pull request |

</details>

## 👩‍🍳 The team

Made with ❤️, Kotlin and too much coffee by:

| | |
|---|---|
| **Ivan** | [@Icayon](https://github.com/Icayon) |
| **Eidur Prévost** | [@Jormungandr54](https://github.com/Jormungandr54) |
| **Whattss** | [@Whattss](https://github.com/Whattss) |

## 📄 License

[MIT](LICENSE): use it, change it, share it. Just keep the credits. Little JetMouse insists.

<p align="center">
  <img src="docs/img/little-jetmouse-avatar.svg" alt="Little JetMouse" width="90"><br>
  <sub>No robot cooks were harmed in the making of this project. Several potatoes were.</sub>
</p>
