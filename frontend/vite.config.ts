import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// En développement, l'API Spring Boot tourne sur 8080 : Vite lui transmet /api et /actuator.
// En production, le build (dist/) est embarqué dans le jar : même origine, aucun proxy.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
      '/actuator': 'http://localhost:8080',
    },
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
    chunkSizeWarningLimit: 800,
  },
})
