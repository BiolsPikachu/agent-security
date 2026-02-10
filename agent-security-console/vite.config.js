import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    host: '0.0.0.0',
    proxy: {
      '/v1': 'http://localhost:8087',
      '/platform': 'http://localhost:8087',
      '/integration': 'http://localhost:8087',
      '/chat': 'http://localhost:8087',
      '/openai': 'http://localhost:8087',
      '/actuator': 'http://localhost:8087'
    }
  }
});
