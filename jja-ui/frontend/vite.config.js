import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// Relative base: the UI works under any jja.base-path (/admin, /backoffice, ...).
// Dev: `npm run dev` proxies /api to a running Spring Boot app.
//   JJA_BACKEND=http://localhost:8080  JJA_BASE=/admin  (defaults shown)
const backend = process.env.JJA_BACKEND || 'http://localhost:8080'
const basePath = process.env.JJA_BASE || '/admin'

export default defineConfig({
  base: './',
  plugins: [vue()],
  server: {
    proxy: {
      '/api': {
        target: backend,
        changeOrigin: true,
        rewrite: (p) => basePath + p,
      },
    },
  },
})
