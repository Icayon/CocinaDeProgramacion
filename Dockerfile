# ═════════════════════════════════════════════════════════════
#  Cooking Code: una sola Dockerfile con dos imágenes finales
#    --target server  → API Ktor (Java 21)
#    --target web     → la web compilada, servida por nginx, que además
#                       reenvía /api/ al servidor (mismo dominio: sin CORS)
#  La usa docker-compose.yml (Coolify). Dominio: https://cookingcode.icayon.dev
# ═════════════════════════════════════════════════════════════

# ── 1. Kotlin: simulador (JVM + JavaScript) y servidor ─────────────────
FROM eclipse-temurin:21-jdk AS kotlin
WORKDIR /app
# Primero solo lo que define el proyecto, para que Docker guarde en caché Gradle y sus dependencias.
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew && ./gradlew --no-daemon --version
COPY kotlin-js-store kotlin-js-store
COPY shared shared
COPY server server
RUN ./gradlew --no-daemon :server:installDist :shared:jsBrowserProductionLibraryDistribution

# ── 2. Web: Vite compila las páginas con el simulador en JavaScript ────
FROM node:22-alpine AS web-build
WORKDIR /app/web
COPY --from=kotlin /app/shared/build/dist/js/productionLibrary /app/shared/build/dist/js/productionLibrary
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
# Dirección pública de la web (la del navegador). La API va en la misma, bajo /api/.
ARG PUBLIC_URL=https://cookingcode.icayon.dev
# true: botones rápidos de los usuarios de prueba en el login.
ARG MOSTRAR_USUARIOS_DEMO=true
ENV VITE_API_URL=${PUBLIC_URL} \
    VITE_MOSTRAR_USUARIOS_DEMO=${MOSTRAR_USUARIOS_DEMO}
RUN npm run build

# ── Imagen final: web ──────────────────────────────────────────────────
FROM nginx:1.27-alpine AS web
COPY docker/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=web-build /app/web/dist /usr/share/nginx/html
EXPOSE 80

# ── Imagen final: servidor ─────────────────────────────────────────────
FROM eclipse-temurin:21-jre AS server
WORKDIR /app
RUN useradd --system --uid 10001 cocina
COPY --from=kotlin /app/server/build/install/server /app/server
COPY levels levels
ENV PORT=8081 \
    NIVELES_DIR=levels \
    APP_ENV=production
USER cocina
EXPOSE 8081
CMD ["/app/server/bin/server"]
