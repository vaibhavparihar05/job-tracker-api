import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// In development the API runs on :8080 (Docker Compose / mvn spring-boot:run)
// and Vite on :5173, which the backend's default CORS list already allows.
// The proxy also lets the app use relative /api URLs, matching production
// same-origin serving. Set VITE_API_BASE_URL to call a different API origin.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
});
