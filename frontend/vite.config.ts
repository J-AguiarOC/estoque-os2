import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

// Em dev, o Vite repassa /api ao Spring (mvn spring-boot:run): mesma origem, sem CORS.
// Em produção, quem faz isso é o Caddy (ver PROGRESSO.md, etapa 5A).
const BACKEND = 'http://localhost:8080';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': BACKEND,
      '/actuator': BACKEND,
    },
  },
  build: {
    outDir: 'dist',
  },
  test: {
    include: ['src/**/*.test.ts'],
  },
});
