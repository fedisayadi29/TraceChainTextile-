import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

// Build de production (servi par nginx) et configuration des tests Vitest (jsdom).
export default defineConfig({
  plugins: [react()],
  build: {
    outDir: 'dist',
    sourcemap: false,
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    restoreMocks: true,
  },
});
