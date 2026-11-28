# Puesta en marcha para el equipo

Guía para que cada compañero tenga todo conectado: GitHub, Entire, Tiger Data, Gemini y el agente de IA.
Tiempo aproximado: 30–45 minutos.

## Qué te tiene que pasar Icayon (por mensaje privado)

| Qué | Para qué |
|---|---|
| Invitación al repositorio `Icayon/CocinaDeProgramacion` | Poder hacer push y pull requests |
| `DATABASE_URL` (cadena de conexión de Tiger) | Que tu servidor se conecte a la base de datos común |
| Invitación al proyecto de Tiger Cloud (si se usa) | Usar el CLI y el MCP de Tiger con tu propia cuenta |

La clave de **Gemini créala tú** en https://aistudio.google.com/apikey: así cada uno tiene su propio
límite de uso y nadie tiene que pasar su clave.

## Paso 1 · Aceptar la invitación de GitHub

Abre el correo de GitHub (o https://github.com/Icayon/CocinaDeProgramacion/invitations) y acepta.

## Paso 2 · Instalar las herramientas

| Herramienta | Cómo | Comprobar |
|---|---|---|
| Git | https://git-scm.com/download/win | `git --version` |
| Node.js LTS | https://nodejs.org | `node --version` |
| IntelliJ IDEA (y/o WebStorm) | https://www.jetbrains.com/idea/ · https://www.jetbrains.com/webstorm/ | — |
| JDK 21 | IntelliJ → *File → Project Structure → SDK → Download JDK* | `java --version` |
| GitHub CLI | `winget install GitHub.cli` y después `gh auth login` | `gh auth status` |
| Entire | `irm https://entire.com/install.ps1 \| iex` | `entire --version` |
| Tiger CLI | Ver https://docs.tigerdata.com (sección Tiger CLI) | `tiger version` |
| Claude Code (u otro agente compatible con Entire) | Plugin de Claude Code en IntelliJ/WebStorm o terminal | — |

**Cierra y vuelve a abrir la terminal** después de instalar: si no, los comandos nuevos no aparecen.

## Paso 3 · Clonar el proyecto y activar Entire

```powershell
git clone https://github.com/Icayon/CocinaDeProgramacion.git
cd CocinaDeProgramacion
entire enable
```

En `entire enable` marca el agente de IA que vas a usar. Hay que hacerlo en cada ordenador
porque los hooks de git son locales.

**Importante:**
- **No marques Claude Code**: sus hooks ya están en el repositorio, con un filtro para que Entire grabe
  solo las sesiones lanzadas desde JetBrains Air (decisión D12 en `docs/DECISIONES.md`). Si lo marcas,
  Entire los añadiría otra vez sin el filtro. Que `entire status` no muestre Claude Code es normal.
- Los hooks usan `sh`: comprueba que `C:\Program Files\Git\bin` está en tu PATH
  (`Get-Command sh` debe encontrarlo). Si no, añádelo y reinicia IntelliJ.

## Paso 4 · Crear tu `.env`

```powershell
Copy-Item .env.example .env
```

Abre `.env` y pega:
- `GEMINI_API_KEY=` → tu clave de Gemini.
- `DATABASE_URL=` → la cadena que te pasó Icayon.
- `JWT_SECRET=` → una clave aleatoria tuya (no se comparte). Genérala en PowerShell y pégala:
  ```powershell
  $b = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
  ```

Comprueba que git lo ignora (debe mostrar una línea con `.gitignore`):

```powershell
git check-ignore -v .env
```

## Paso 5 · Tiger Data y su MCP (opcional pero recomendado)

Si te han invitado al proyecto de Tiger Cloud:

```powershell
tiger auth login
tiger db ping
tiger mcp install claude-code
```

(Cambia `claude-code` por `cursor`, `gemini`, `vscode`… según tu agente.) Reinicia el agente para que cargue el MCP.

Sin invitación, la `DATABASE_URL` es suficiente para que el servidor funcione; solo te faltará el MCP.

## Paso 6 · Prueba completa

```powershell
./scripts/publicar.ps1 -NuevaRama test/tu-nombre
```

Añade una línea al final de `CHANGELOG.md`, por ejemplo `- Prueba de configuración de <tu nombre>`, y:

```powershell
./scripts/publicar.ps1 -Mensaje "Prueba de configuración de <tu nombre>"
entire checkpoint list
```

Debe crearse el pull request y aparecer un checkpoint. Avisa al equipo y **cierra el pull request sin fusionarlo**.

## Si algo falla

| Problema | Solución |
|---|---|
| `no se reconoce el término 'tiger'` (o `entire`, `gh`) | Cierra y abre la terminal |
| `scripts/publicar.ps1 no se puede cargar… ejecución de scripts deshabilitada` | `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned` |
| `Permission denied` al hacer push | No has aceptado la invitación de GitHub o falta `gh auth login` |
| El script dice que hay un secreto | Busca la clave en tus cambios y cámbiala por `System.getenv("…")` |
| El servidor dice `Faltan variables obligatorias: JWT_SECRET` o que es demasiado corta | Añade `JWT_SECRET` a tu `.env` (Paso 4) y vuelve a arrancar |
| `entire checkpoint list` vacío | Comprueba que en `entire enable` marcaste el agente que estás usando |

## Prompt para pegar en tu agente de IA

```
Estoy configurando el proyecto CocinaDeProgramacion en Windows. Sigue la guía
docs/PARA_COMPANEROS.md del repositorio paso a paso: comprueba cada herramienta,
dime qué me falta instalar y espera a que lo instale. NUNCA me pidas que pegue
claves ni contraseñas en el chat: el archivo .env lo relleno yo a mano, porque
esta conversación la guarda Entire y se sube al repositorio.
```
