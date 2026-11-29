import { existsSync, statSync } from 'node:fs';
import { resolve } from 'node:path';
import { defineConfig } from 'vite';

// Vite pre-empaqueta `cocina-shared` (el simulador compilado a JS) en node_modules/.vite y no se entera de
// que `shared/` se ha vuelto a compilar: la web seguiría usando el simulador viejo aunque reinicies Vite. La
// fecha del archivo entra en la configuración de optimizeDeps: tras recompilar shared/, basta con reiniciar
// Vite (`npm run dev`) para que lo vuelva a empaquetar.
const simulador = resolve(__dirname, '../shared/build/dist/js/productionLibrary/CocinaDeProgramacion-shared.js');
const versionSimulador = existsSync(simulador) ? String(Math.round(statSync(simulador).mtimeMs)) : '0';

export default defineConfig({
  server: {
    port: 5173,
    strictPort: true,
  },
  optimizeDeps: {
    include: ['cocina-shared'],
    esbuildOptions: {
      define: { __VERSION_SIMULADOR__: JSON.stringify(versionSimulador) },
    },
  },
  build: {
    commonjsOptions: {
      include: [/productionLibrary/, /node_modules/],
    },
    rollupOptions: {
      input: {
        main: resolve(__dirname, 'index.html'),
        intro: resolve(__dirname, 'intro.html'),
        login: resolve(__dirname, 'login.html'),
        alumno: resolve(__dirname, 'alumno.html'),
        profesor: resolve(__dirname, 'profesor.html'),
      },
    },
  },
});
