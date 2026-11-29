# Cooking Code con Docker

Para montarlo en un servidor propio. Hacen falta **Docker** y **Docker Compose** (`docker compose version`).

## Qué se levanta

| Contenedor | Qué es | Puerto |
|---|---|---|
| `web` | nginx con la web compilada. Reenvía `/api/` al servidor, así que todo va en el mismo dominio | `WEB_PORT` (8080) hacia fuera |
| `server` | API Ktor (Java 21) con el simulador y las recetas de `levels/` | 8081, **solo dentro** de Docker |
| `db` (opcional) | Postgres + TimescaleDB propio, en vez de Tiger Data | solo dentro de Docker |

Las claves **nunca** entran en las imágenes: el servidor las recibe del `.env` al arrancar (`.dockerignore` lo deja fuera).

## Ponerlo en marcha

```bash
git clone https://github.com/Icayon/CocinaDeProgramacion.git
cd CocinaDeProgramacion
cp .env.example .env
nano .env        # GEMINI_API_KEY, DATABASE_URL, JWT_SECRET y PUBLIC_URL
docker compose up -d --build
```

- `PUBLIC_URL` es la dirección con la que se entra desde el navegador, por ejemplo `http://203.0.113.10:8080` o
  `https://cocina.midominio.com`. Se graba en la web al compilar: si la cambias, vuelve a ejecutar
  `docker compose up -d --build`.
- `JWT_SECRET` en Linux: `openssl rand -base64 48`.
- La primera vez tarda unos minutos (Gradle y npm descargan todo). Las siguientes usan la caché.
- Al arrancar, el servidor crea las tablas (Flyway) y los usuarios de prueba.

## Comandos útiles

```bash
docker compose ps                    # estado
docker compose logs -f server        # registros del servidor
git pull && docker compose up -d --build   # actualizar a la última versión
docker compose down                  # parar (los datos de la base de datos se conservan)
```

## Base de datos propia (sin Tiger Data)

1. En el `.env`: `DB_PASSWORD=una-contraseña-larga` y `DATABASE_URL=postgres://cocina:una-contraseña-larga@db:5432/cocina`.
2. `docker compose --profile db up -d --build`

Los datos quedan en el volumen `datos-db`. TimescaleDB ya viene activado en esa imagen.

## HTTPS

El contenedor `web` sirve HTTP. Para HTTPS, pon delante el proxy que ya uses (Caddy, Traefik, nginx con Certbot…)
apuntando a `localhost:WEB_PORT`, y pon `PUBLIC_URL=https://tu-dominio`. Si ese proxy está en la misma máquina,
puedes publicar la web solo en local: `WEB_PORT=127.0.0.1:8080`.

## Demo abierta a cualquiera

Los usuarios de prueba tienen contraseñas públicas. En un servidor abierto a internet, valora en el `.env`:
`LOGIN_PRUEBA_ACTIVO=false`, `REGISTRO_PROFESOR_ACTIVO=false` y `VITE_MOSTRAR_USUARIOS_DEMO=false`
(ver `docs/DECISIONES.md`, D14 y D15).

## Límite de registros por IP

Detrás de nginx todas las peticiones llegan desde el contenedor `web`. Por eso `docker-compose.yml` pone
`CONFIAR_EN_PROXY=true`: el servidor cuenta los registros por la IP real que nginx escribe en `X-Real-IP` (nginx
pisa la que pudiera mandar el navegador). Es seguro porque al servidor no se puede llegar sin pasar por nginx.
Fuera de Docker se queda en `false`.
