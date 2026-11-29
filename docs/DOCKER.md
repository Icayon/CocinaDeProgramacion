# Cooking Code en Coolify

Dos contenedores; el proxy (Traefik, en Coolify) reparte por ruta en el mismo dominio:

| Dirección | Contenedor | Puerto |
|---|---|---|
| `https://cookingcode.icayon.dev/api/…` | `server`: API Ktor (Java 21) | 8081 |
| `https://cookingcode.icayon.dev/…` | `web`: Node (`serve`) con la web compilada | 3000 |

La base de datos es la de **Tiger Data** (cloud): no se despliega ningún Postgres.
Las claves **nunca** entran en las imágenes (`.dockerignore` deja fuera el `.env`): Coolify se las pasa al arrancar.

## El proxy

- `/api` va a `server:8081` **sin quitar el prefijo**: el servidor espera las rutas completas (`/api/auth/login`…).
  Si en Coolify pones al servicio `server` el dominio `https://cookingcode.icayon.dev/api`, comprueba que no
  añade un *strip prefix*.
- Todo lo demás va a `web:3000`.
- `CONFIAR_EN_PROXY=true` (por defecto en el compose): el servidor lee la IP del visitante de `X-Real-IP`, que
  Traefik sobrescribe siempre. Así el límite de registros cuenta por visitante. Si al servidor se pudiera llegar
  sin pasar por el proxy (un puerto publicado), ponlo a `false`.

## Crear el recurso en Coolify

1. **+ New → Resource → Docker Compose**: repositorio `Icayon/CocinaDeProgramacion`, rama `main`,
   Docker Compose Location `/docker-compose.yml`.
2. Dominios: `web` → `https://cookingcode.icayon.dev` (puerto 3000); `server` → `/api` del mismo dominio (puerto 8081).
3. **Environment Variables** (Coolify las saca del `docker-compose.yml`):

   | Variable | Valor |
   |---|---|
   | `GEMINI_API_KEY` | Obligatoria |
   | `DATABASE_URL` | Obligatoria: la de Tiger Data (`postgres://tsdbadmin:…@…:…/tsdb?sslmode=require`) |
   | `JWT_SECRET` | Obligatoria, 32 caracteres o más (`openssl rand -base64 48`) |
   | `PUBLIC_URL` | `https://cookingcode.icayon.dev` (por defecto) |
   | `LOGIN_PRUEBA_ACTIVO`, `REGISTRO_ACTIVO`, `REGISTRO_PROFESOR_ACTIVO`, `VITE_MOSTRAR_USUARIOS_DEMO`, `DATOS_DEMO`, `CONFIAR_EN_PROXY` | Opcionales |

   `PUBLIC_URL` y `VITE_MOSTRAR_USUARIOS_DEMO` se graban en la web al compilar: si las cambias, vuelve a desplegar.
4. **Deploy**. La primera vez tarda unos minutos (Gradle y npm descargan todo) y Gradle usa hasta 2 GB de RAM.
   Al arrancar, el servidor aplica las migraciones (Flyway) y crea los usuarios de prueba si faltan.

## Comprobar que funciona

- `https://cookingcode.icayon.dev` abre la intro.
- `https://cookingcode.icayon.dev/api/recetas` responde **401** (pide iniciar sesión): la API está viva.
  Si da 404, el proxy está quitando el prefijo `/api`.
- En los logs de `server` sale `Servidor en http://localhost:8081`.

## Demo abierta a cualquiera

Los usuarios de prueba tienen contraseñas públicas. Para una demo abierta a internet, valora
`LOGIN_PRUEBA_ACTIVO=false`, `REGISTRO_PROFESOR_ACTIVO=false` y `VITE_MOSTRAR_USUARIOS_DEMO=false`
(ver `docs/DECISIONES.md`, D14 y D15).

## La imagen web

`node:22-alpine` con [`serve`](https://www.npmjs.com/package/serve) sirviendo `dist/` en el puerto 3000, como
usuario `node`. `docker/serve.json` desactiva `cleanUrls` (la app enlaza a `index.html?receta=…` y la redirección a
`/index` perdería el parámetro) y da caché larga a `assets/` (archivos con hash de Vite).
