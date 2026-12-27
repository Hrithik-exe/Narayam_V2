import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

export default defineConfig({
  // Absolute asset URLs, so deep SPA links served by Spring Boot still find /assets/.
  base: '/',
  plugins: [react(), tailwindcss()],
});
