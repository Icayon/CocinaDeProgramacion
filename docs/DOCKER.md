# Cooking Code en Coolify

Dos contenedores, cada uno con su dominio:

| Dominio | Contenedor | Puerto |
|---|---|---|
| `https://cookingcode.icayon.dev` | `web`: Node (`serve`) con la web compilada | 3000 |
| `https://api.cookingcode.icayon.dev` | `server`: API Ktor (Java 21); rutas `/api/…` | 8081 |

La base de datos es la de **Tiger Data** (cloud): no se despliega ningún Postgres.
Las claves **nunca** entran en las imágenes (`.dockerignore` deja fuera el `.env`): Coolify se las pasa al arrancar.

Cómo se encuentran las dos partes:
- **La web sabe dónde está la API** por `API_URL`, que se graba en la web al compilar (llama a `${API_URL}/api/…`).
- **La API solo acepta a la web** por `PUBLIC_URL` (CORS): el navegador solo puede llamarla desde ese origen.

## Crear el recurso en Coolify

1. **+ New → Resource → Docker Compose**: repositorio `Icayon/CocinaDeProgramacion`, rama `main`,
   Docker Compose Location `/docker-compose.yml`.
2. Dominios (en cada servicio, sin ruta):
   - `web` → `https://cookingcode.icayon.dev` (puerto 3000)
   - `server` → `https://api.cookingcode.icayon.dev` (puerto 8081)

   Con `https://` Coolify saca el certificado. Los dos registros DNS deben apuntar al servidor.
3. **Environment Variables** (Coolify las saca del `docker-compose.yml`):

   | Variable | Valor |
   |---|---|
   | `GEMINI_API_KEY` | Obligatoria |
   | `DATABASE_URL` | Obligatoria: la de Tiger Data (`postgres://tsdbadmin:…@…:…/tsdb?sslmode=require`) |
   | `JWT_SECRET` | Obligatoria, 32 caracteres o más (`openssl rand -base64 48`) |
   | `PUBLIC_URL` | Origen de la web, para CORS. Por defecto `https://cookingcode.icayon.dev` |
   | `API_URL` | Dirección de la API, para la web. Por defecto `https://api.cookingcode.icayon.dev` |
   | `LOGIN_PRUEBA_ACTIVO`, `REGISTRO_ACTIVO`, `REGISTRO_PROFESOR_ACTIVO`, `VITE_MOSTRAR_USUARIOS_DEMO`, `DATOS_DEMO`, `CONFIAR_EN_PROXY` | Opcionales |

   `API_URL` y `VITE_MOSTRAR_USUARIOS_DEMO` se graban en la web al compilar: si las cambias, vuelve a desplegar.
4. **Deploy**. La primera vez tarda unos minutos (Gradle y npm descargan todo) y Gradle usa hasta 2 GB de RAM.
   Al arrancar, el servidor aplica las migraciones (Flyway) y crea los usuarios de prueba si faltan.

## Comprobar que funciona

- `https://api.cookingcode.icayon.dev/api/health` responde `{"status":"ok"}`.
- `https://api.cookingcode.icayon.dev/api/recetas` responde **401** (pide iniciar sesión).
- `https://cookingcode.icayon.dev` abre la web y se puede entrar con un usuario de prueba.
  Si el login falla con un error de CORS en la consola del navegador, revisa que `PUBLIC_URL` coincide exactamente
  con la dirección de la web (mismo `https://`, sin barra al final).

## Demo abierta a cualquiera

Los usuarios de prueba tienen contraseñas públicas. Para una demo abierta a internet, valora
`LOGIN_PRUEBA_ACTIVO=false`, `REGISTRO_PROFESOR_ACTIVO=false` y `VITE_MOSTRAR_USUARIOS_DEMO=false`
(ver `docs/DECISIONES.md`, D14 y D15).

## IP real y límite de registros

`CONFIAR_EN_PROXY=true` (por defecto en el compose): el servidor lee la IP del visitante de `X-Real-IP`, que Traefik
sobrescribe siempre. Así el límite de registros cuenta por visitante. Si al servidor se pudiera llegar sin pasar por
Traefik (un puerto publicado), ponlo a `false`.

## La imagen web

`node:22-alpine` con [`serve`](https://www.npmjs.com/package/serve) sirviendo `dist/` en el puerto 3000, como
usuario `node`. `docker/serve.json` sirve `index.html` en `/`, no lista carpetas, desactiva `cleanUrls` (la app
enlaza a `index.html?receta=…` y la redirección a `/index` perdería el parámetro) y da caché larga a `assets/`.
