# Cooking Code en Coolify

| Dirección | Qué es |
|---|---|
| `https://cookingcode.icayon.dev` | La web (contenedor `web`: nginx con la web compilada) |
| `https://cookingcode.icayon.dev/api/` | La API (nginx la reenvía al contenedor `server`, Ktor en Java 21) |

La base de datos es la de **Tiger Data** (cloud): no se despliega ningún Postgres.

```
Navegador ──HTTPS──▶ Traefik (Coolify) ──▶ web (nginx :80) ──/api/──▶ server (Ktor :8081) ──▶ Tiger Data
```

Solo `web` lleva dominio. `server` no se publica: solo lo ve nginx por la red interna del compose.
Las claves **nunca** entran en las imágenes (`.dockerignore` deja fuera el `.env`): Coolify se las pasa al arrancar.

## Crear el recurso en Coolify

1. **+ New → Resource → Docker Compose** (repositorio de GitHub `Icayon/CocinaDeProgramacion`, rama `main`).
   - Build Pack: **Docker Compose**. Docker Compose Location: `/docker-compose.yml`.
2. En el servicio **web**: Domains → `https://cookingcode.icayon.dev` (puerto 80; Coolify configura Traefik y el
   certificado). El servicio **server** se deja **sin dominio**.
3. **Environment Variables** (Coolify las saca del `docker-compose.yml`):

   | Variable | Valor |
   |---|---|
   | `GEMINI_API_KEY` | Obligatoria |
   | `DATABASE_URL` | Obligatoria: la de Tiger Data (`postgres://tsdbadmin:…@…:…/tsdb?sslmode=require`) |
   | `JWT_SECRET` | Obligatoria, 32 caracteres o más (`openssl rand -base64 48`) |
   | `PUBLIC_URL` | `https://cookingcode.icayon.dev` (por defecto) |
   | `LOGIN_PRUEBA_ACTIVO`, `REGISTRO_ACTIVO`, `REGISTRO_PROFESOR_ACTIVO`, `VITE_MOSTRAR_USUARIOS_DEMO`, `DATOS_DEMO` | Opcionales (ver abajo) |

   `PUBLIC_URL` y `VITE_MOSTRAR_USUARIOS_DEMO` se graban en la web al compilar: si las cambias, vuelve a desplegar.
4. **Deploy**. La primera vez tarda unos minutos (Gradle y npm descargan todo) y Gradle usa hasta 2 GB de RAM.
   Al arrancar, el servidor aplica las migraciones (Flyway) y crea los usuarios de prueba si faltan.

## Comprobar que funciona

- `https://cookingcode.icayon.dev` abre la intro.
- `https://cookingcode.icayon.dev/api/recetas` responde **401** (pide iniciar sesión): la API está viva.
- En los logs de `server` sale `Servidor en http://localhost:8081`.

## Demo abierta a cualquiera

Los usuarios de prueba tienen contraseñas públicas. Para una demo abierta a internet, valora
`LOGIN_PRUEBA_ACTIVO=false`, `REGISTRO_PROFESOR_ACTIVO=false` y `VITE_MOSTRAR_USUARIOS_DEMO=false`
(ver `docs/DECISIONES.md`, D14 y D15).

## IP real y límite de registros

Traefik pone la IP del visitante en `X-Real-IP`; nginx solo la acepta si viene de una red interna (`set_real_ip_from`)
y se la pasa al servidor. `docker-compose.yml` pone `CONFIAR_EN_PROXY=true`, así que el límite de registros por IP
cuenta por visitante y no por la IP de nginx. Fuera de Docker se queda en `false`.

## Probarlo en local (sin Coolify)

```bash
cp .env.example .env    # rellena las claves; Compose lee ese .env para las variables ${...}
PUBLIC_URL=http://localhost:8080 docker compose -f docker-compose.yml -f - up --build <<'EOF'
services:
  web:
    ports: ["8080:80"]
EOF
```
