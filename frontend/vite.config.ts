import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

/**
 * Vite proxies `/api/*` to the Spring Boot app in `backend/` (port 8080), with
 * `/api` stripped, so `/api/user` reaches `GET /user` and `/api/food/calories`
 * reaches `POST /food/calories`.
 *
 * Proxying keeps the browser on one origin, so Spring's session cookie works
 * without CORS credentials. Port 3000 matches `app.cors.allowed-origin` in
 * application.properties for anyone calling the backend directly instead.
 */
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', ['VITE_', 'CALOJOY_'])
  const proxy = {
    '/api': {
      target: env.CALOJOY_API_URL || 'http://127.0.0.1:8080',
      changeOrigin: true,
      rewrite: (path: string) => path.replace(/^\/api/, ''),
    },
  }

  return {
    plugins: [react()],
    server: { port: 3000, proxy },
    preview: { port: 3000, proxy },
  }
})
