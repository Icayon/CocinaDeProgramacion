import { resolve } from 'node:path';
import { defineConfig } from 'vite';

export default defineConfig({
  server: {
    port: 5173,
    strictPort: true,
  },
  optimizeDeps: {
    include: ['cocina-shared'],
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
