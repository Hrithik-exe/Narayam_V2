import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

export default defineConfig({
  // Absolute asset URLs, so deep SPA links served by Spring Boot still find /assets/.
  base: '/',
  plugins: [react(), tailwindcss()],
  server: {
    // Loopback only: never reachable from the network.
    host: 'localhost',
    port: 5173,
    proxy: {
      // changeOrigin stays false so the backend's host check sees the real loopback Host header.
      '/api': { target: 'http://127.0.0.1:18080', changeOrigin: false },
    },
  },
});
