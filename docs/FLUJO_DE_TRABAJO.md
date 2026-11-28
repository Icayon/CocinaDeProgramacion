# Flujo de trabajo del equipo

## 1. Instalación (cada uno, una vez)

| Qué | Cómo |
|---|---|
| Git | https://git-scm.com/download/win |
| JDK 21 | Desde IntelliJ: *File → Project Structure → SDK → Download JDK* |
| Node.js LTS | https://nodejs.org (para la web con Vite y Three.js) |
| IntelliJ IDEA | https://www.jetbrains.com/idea/ (con plugins Kotlin Multiplatform y Ktor) |
| WebStorm | https://www.jetbrains.com/webstorm/ (para quien haga la web, si no usa IntelliJ Ultimate) |
| GitHub CLI | `winget install GitHub.cli` y después `gh auth login` |
| Entire CLI | `irm https://entire.com/install.ps1 \| iex` |
| Tiger CLI | Ver https://docs.tigerdata.com y después `tiger auth login` |
| MCP de Tiger | `tiger mcp install claude-code` (o el agente que uses) |

Después:

```powershell
git clone https://github.com/Icayon/CocinaDeProgramacion.git
cd CocinaDeProgramacion
entire enable
Copy-Item .env.example .env   # y pega las claves que te pasen por privado
```

## 2. Cada tarea

1. Empezar desde `main` actualizado y crear una rama:
   ```powershell
   ./scripts/publicar.ps1 -NuevaRama feat/simulador-verter
   ```
2. Programar (con Claude Code en IntelliJ; Entire graba la sesión).
3. **Documentar el cambio** en `CHANGELOG.md` (y en `docs/DECISIONES.md` si has decidido algo).
4. Subir:
   ```powershell
   ./scripts/publicar.ps1 -Mensaje "Añade la instrucción inclinarMano al simulador"
   ```
   El script comprueba que no subes secretos, hace commit, push y abre (o actualiza) el pull request.
5. Otro compañero revisa y fusiona el pull request en `main`.

## 3. Nombres de ramas

| Prefijo | Uso |
|---|---|
| `feat/` | Algo nuevo |
| `fix/` | Arreglo |
| `docs/` | Solo documentación |
| `chore/` | Configuración, dependencias |

## 4. Reparto

| Persona | Parte | Carpeta |
|---|---|---|
| A · Motor | Tipos, simulador, recetas | `shared/`, `levels/` |
| B · Visual | Cocina 3D con Three.js, robot, Blockly, controles | `web/` |
| C · Backend e IA | Ktor, Tiger Data, Gemini, panel del profesor | `server/` |

## 5. Seguridad

- Las claves van **solo** en `.env` (ignorado por git) y se pasan por mensaje privado.
- **Nunca** pegues claves en un prompt: Entire sube las conversaciones.
- Las claves solo las usa el servidor; el frontend se ejecuta en el navegador.
- Si una clave se sube por error: revócala y crea otra (borrarla del repositorio no basta).
