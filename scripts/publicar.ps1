<#
.SYNOPSIS
  Sube tus cambios a GitHub de forma segura: comprueba secretos, hace commit,
  push y abre (o actualiza) el pull request.

.EXAMPLE
  ./scripts/publicar.ps1 -NuevaRama feat/simulador-verter
  Actualiza main y crea la rama para empezar una tarea.

.EXAMPLE
  ./scripts/publicar.ps1 -Mensaje "Añade inclinarMano al simulador"
  Commit + push + pull request de la rama actual.

.PARAMETER Mensaje
  Mensaje del commit (qué has hecho).
.PARAMETER NuevaRama
  Crea una rama nueva desde main actualizado y termina.
.PARAMETER SinChangelog
  Permite subir sin haber tocado CHANGELOG.md (no recomendado).
.PARAMETER SinPR
  Hace push pero no abre el pull request.
#>
[CmdletBinding()]
param(
  [string]$Mensaje,
  [string]$NuevaRama,
  [switch]$SinChangelog,
  [switch]$SinPR
)

# 'Continue' a propósito: en PowerShell 5.1, con 'Stop', cualquier mensaje de git
# por stderr (p. ej. el progreso de push) se convierte en un error que corta el script.
# Los fallos reales se detectan con $LASTEXITCODE.
$ErrorActionPreference = 'Continue'

function Write-Paso($t)  { Write-Host "`n▶ $t" -ForegroundColor Cyan }
function Write-Ok($t)    { Write-Host "  ✔ $t" -ForegroundColor Green }
function Write-Aviso($t) { Write-Host "  ⚠ $t" -ForegroundColor Yellow }
function Stop-Error($t)  { Write-Host "  ✖ $t" -ForegroundColor Red; exit 1 }

function Invoke-Git {
  # Ejecuta git sin que PowerShell 5.1 convierta stderr en errores.
  $out = & git @args 2>&1 | ForEach-Object { "$_" }
  if ($LASTEXITCODE -ne 0) { Stop-Error "git $($args -join ' ') falló:`n$($out -join "`n")" }
  return $out
}

# ── 0. Comprobaciones básicas ─────────────────────────────────────────────
if (-not (Get-Command git -ErrorAction SilentlyContinue)) { Stop-Error "No se encuentra git." }
$raiz = (& git rev-parse --show-toplevel 2>$null)
if (-not $raiz) { Stop-Error "No estás dentro del repositorio CocinaDeProgramacion." }
Set-Location $raiz

# ── Modo: empezar una tarea nueva ────────────────────────────────────────
if ($NuevaRama) {
  if ($NuevaRama -notmatch '^(feat|fix|docs|chore|test)/[a-z0-9._-]+$') {
    Stop-Error "Nombre de rama no válido. Usa feat/..., fix/..., docs/..., chore/... o test/... en minúsculas."
  }
  if (Invoke-Git status --porcelain) { Stop-Error "Tienes cambios sin subir. Súbelos o guárdalos antes de cambiar de tarea." }
  Write-Paso "Actualizando main"
  Invoke-Git checkout main | Out-Null
  Invoke-Git pull --ff-only origin main | Out-Null
  Write-Ok "main al día"
  Write-Paso "Creando la rama $NuevaRama"
  Invoke-Git checkout -b $NuevaRama | Out-Null
  Write-Ok "Listo. Ya puedes trabajar en $NuevaRama."
  exit 0
}

if (-not $Mensaje) { Stop-Error 'Falta el mensaje. Ejemplo: ./scripts/publicar.ps1 -Mensaje "Qué has hecho"' }

$rama = (Invoke-Git rev-parse --abbrev-ref HEAD) | Select-Object -First 1
if ($rama -in 'main', 'master') {
  Stop-Error "Estás en '$rama'. Crea una rama primero: ./scripts/publicar.ps1 -NuevaRama feat/mi-tarea"
}

# ── 1. Preparar cambios ──────────────────────────────────────────────────
Write-Paso "Preparando cambios en la rama $rama"
Invoke-Git add -A | Out-Null
$archivos = @(Invoke-Git diff --cached --name-only | Where-Object { $_ })
if ($archivos.Count -eq 0) { Write-Aviso "No hay cambios nuevos que subir."; }
else { $archivos | ForEach-Object { Write-Host "    $_" } }

# ── 2. Comprobación de secretos ──────────────────────────────────────────
Write-Paso "Buscando secretos"
$prohibidos = $archivos | Where-Object {
  ($_ -match '(^|/)\.env($|\.)' -and $_ -notmatch '\.env\.example$') -or
  $_ -match '\.(pem|key)$' -or $_ -match 'settings\.local\.json$'
}
if ($prohibidos) {
  Invoke-Git reset -q | Out-Null
  Stop-Error "Estos archivos NO deben subirse: $($prohibidos -join ', '). Revisa el .gitignore."
}

# Dos comprobaciones:
#  A) Valores REALES de tu .env (claves, contraseñas, secretos, URL de la base de datos).
#     Si aparecen en cualquier archivo, se bloquea SIEMPRE, también en tests.
#  B) Patrones con forma de clave (AIza…, postgres://usuario:contraseña@…, claves privadas…).
#     Fuera de los tests bloquean; dentro de los tests (datos de mentira para probar)
#     solo avisan, porque los valores reales ya los vigila la comprobación A.
# Se excluye este propio script (contiene los patrones de búsqueda) y se ignoran
# los ejemplos con contraseñas de mentira evidentes.

$valores = @()
if (Test-Path .env) {
  foreach ($l in Get-Content .env) {
    if ($l -match '^\s*([A-Z0-9_]+)\s*=\s*(.+)$') {
      $nombre = $matches[1]; $v = $matches[2].Trim().Trim('"', "'")
      if ($nombre -match 'KEY|SECRET|PASSWORD|TOKEN|DATABASE_URL|CLIENT_SECRET') {
        if ($v.Length -ge 8) { $valores += $v }
        if ($v -match '://[^:/\s]+:([^@\s]+)@') { $valores += $matches[1] }
      }
    }
  }
}
$valores = @($valores | Where-Object { $_.Length -ge 8 } | Select-Object -Unique)

$patrones = @(
  'AIza[0-9A-Za-z_\-]{35}',
  'AQ\.[0-9A-Za-z_\-]{30,}',
  'postgres(ql)?://[^:\s/]+:[^@\s]{6,}@',
  '-----BEGIN [A-Z ]*PRIVATE KEY-----',
  'gh[pousr]_[0-9A-Za-z]{30,}',
  'sk-[0-9A-Za-z_\-]{30,}'
)
$mentira = '://[^:\s/]+:(CONTRASE(Ñ|N)A|contrase(ñ|n)a|PASSWORD|password|secreto|SECRETO|xxxx+)@'

$bloqueos = @(); $avisos = @()
$archivo = $null; $linea = 0
foreach ($l in (& git diff --cached -U0 -- . ':(exclude)scripts/publicar.ps1' 2>$null)) {
  if ($l -match '^\+\+\+ b/(.+)$') { $archivo = $matches[1]; continue }
  if ($l -match '^@@ -\d+(,\d+)? \+(\d+)') { $linea = [int]$matches[2] - 1; continue }
  if ($l -notmatch '^\+' -or $l -match '^\+\+\+') { continue }
  $linea++
  $donde = "${archivo}:$linea"
  if ($valores | Where-Object { $l.Contains($_) }) { $bloqueos += "$donde (valor real de tu .env)"; continue }
  $limpia = $l -replace $mentira, '://ejemplo@'
  if ($patrones | Where-Object { $limpia -match $_ }) {
    $esTest = $archivo -match '(^|/)(src/test|src/\w*Test|test|tests|__tests__)/|\.(test|spec)\.\w+$'
    if ($esTest) { $avisos += $donde } else { $bloqueos += "$donde (parece una clave)" }
  }
}

if ($bloqueos) {
  Invoke-Git reset -q | Out-Null
  Stop-Error ("Parece que vas a subir una clave o contraseña. No se ha subido nada.`n" +
    "    Revisa estas líneas y usa variables de entorno:`n      " + ($bloqueos -join "`n      "))
}
if ($avisos) {
  Write-Aviso ("Datos con forma de clave en tests (no coinciden con tu .env, se permiten): " + ($avisos -join ', '))
}
Write-Ok "Sin secretos"

# ── 3. Documentación ─────────────────────────────────────────────────────
Write-Paso "Comprobando la documentación"
& git fetch -q origin main 2>$null | Out-Null
$base = (& git merge-base HEAD origin/main 2>$null)
$tocados = @()
if ($base) { $tocados += (& git diff --name-only $base HEAD 2>$null) }
$tocados += $archivos
if ($tocados -notcontains 'CHANGELOG.md') {
  if ($SinChangelog) { Write-Aviso "Subiendo sin actualizar CHANGELOG.md (forzado con -SinChangelog)." }
  else {
    Invoke-Git reset -q | Out-Null
    Stop-Error "No has actualizado CHANGELOG.md. Añade qué has cambiado y por qué (o usa -SinChangelog)."
  }
} else { Write-Ok "CHANGELOG.md actualizado" }

# ── 4. Commit ────────────────────────────────────────────────────────────
if ($archivos.Count -gt 0) {
  Write-Paso "Haciendo commit (Entire guardará el checkpoint de la sesión de IA)"
  $out = & git commit -m $Mensaje 2>&1 | ForEach-Object { "$_" }
  if ($LASTEXITCODE -ne 0) { Stop-Error "El commit falló:`n$($out -join "`n")" }
  Write-Ok "Commit creado"
}

# ── 5. Push ──────────────────────────────────────────────────────────────
Write-Paso "Subiendo a GitHub"
$out = & git push -u origin $rama 2>&1 | ForEach-Object { "$_" }
if ($LASTEXITCODE -ne 0) { Stop-Error "El push falló:`n$($out -join "`n")" }
Write-Ok "Rama $rama subida"

# ── 5b. Sesiones de Claude en JetBrains Air → Entire ─────────────────────
# Dentro de Air los hooks de Entire no llegan a ejecutarse, así que se adjuntan aquí las
# sesiones de Claude lanzadas desde Air (entrypoint "cli") que han trabajado en este
# proyecto desde el commit anterior. Las de la app de escritorio ("claude-desktop") no.
# Entire tapa los correos antes de guardarlas (regla de .entire/settings.json).
$entire = Get-Command entire -ErrorAction SilentlyContinue
if (-not $entire -and (Test-Path "$env:USERPROFILE\.local\bin\entire.exe")) { $entire = Get-Item "$env:USERPROFILE\.local\bin\entire.exe" }
$carpetaSesiones = Join-Path $env:USERPROFILE (".claude\projects\" + ($raiz -replace '[:\\/]', '-'))
if ($entire -and (Test-Path $carpetaSesiones)) {
  Write-Paso "Adjuntando a Entire las sesiones de Claude en Air"
  $desde = [datetime]::Parse((& git log -1 --format=%cI HEAD~1 2>$null))
  $adjuntas = 0
  foreach ($s in Get-ChildItem $carpetaSesiones -Filter *.jsonl | Where-Object { $_.LastWriteTime -gt $desde }) {
    $origen = $null
    foreach ($l in [IO.File]::ReadLines($s.FullName)) { if ($l -match '"entrypoint":"([^"]+)"') { $origen = $matches[1]; break } }
    if ($origen -ne 'cli') { continue }
    $id = $s.BaseName
    $out = & $entire.Source session attach $id --commit HEAD --force 2>&1 | ForEach-Object { "$_" }
    if ($LASTEXITCODE -eq 0) { $adjuntas++; Write-Ok "Sesión $($id.Substring(0,8)) adjuntada" }
    else { Write-Aviso "Sesión $($id.Substring(0,8)) no adjuntada: $(($out | Select-Object -Last 1))" }
  }
  if ($adjuntas -eq 0) { Write-Aviso "No hay sesiones nuevas de Claude en Air para adjuntar." }
}

# ── 6. Pull request ──────────────────────────────────────────────────────
if ($SinPR) { exit 0 }
if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
  Write-Aviso "GitHub CLI (gh) no está instalado: abre el pull request en la web de GitHub."
  exit 0
}
# gh puede añadir textos de ayuda a su salida: nos quedamos solo con el enlace del pull request.
function Get-UrlPr($texto) { ($texto | Select-String -Pattern 'https://github\.com/\S+/pull/\d+' -AllMatches | Select-Object -First 1).Matches.Value | Select-Object -First 1 }
$pr = Get-UrlPr (& gh pr view $rama --json url --jq .url 2>$null)
if ($LASTEXITCODE -eq 0 -and $pr) {
  Write-Ok "Pull request actualizado: $pr"
} else {
  Write-Paso "Abriendo pull request hacia main"
  $out = & gh pr create --base main --head $rama --title $Mensaje --body "Cambios descritos en CHANGELOG.md.`n`nSesiones de IA: ver checkpoints de Entire de esta rama." 2>&1 | ForEach-Object { "$_" }
  if ($LASTEXITCODE -ne 0) { Write-Aviso "No se pudo abrir el pull request:`n$($out -join "`n")" }
  else { Write-Ok "Pull request: $(Get-UrlPr $out)" }
}
