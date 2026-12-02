import { fileURLToPath, URL } from 'node:url'

import vue from '@vitejs/plugin-vue'
import { loadEnv } from 'vite'
import { defineConfig } from 'vitest/config'

const DEFAULT_ADMIN_FACADE_URL = 'http://127.0.0.1:8088'
const DEFAULT_GRAFANA_URL = 'http://127.0.0.1:3000'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  return {
    // edge serves this app under /admin/, next to the client app at /.
    base: '/admin/',
    plugins: [vue()],
    resolve: {
      alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
    },
    server: {
      host: '127.0.0.1',
      proxy: {
        '/api/admin': env.ADMIN_FACADE_URL || DEFAULT_ADMIN_FACADE_URL,
        '/grafana': env.GRAFANA_URL || DEFAULT_GRAFANA_URL,
      },
    },
    test: {
      environment: 'happy-dom',
      include: ['src/**/*.test.ts'],
      restoreMocks: true,
      unstubGlobals: true,
    },
  }
})
