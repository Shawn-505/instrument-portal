import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const proxy = {
    '^/(api|monitor|profile)/': {
      target: env.BACKEND_ORIGIN || 'http://127.0.0.1:8080',
      changeOrigin: true,
    },
  }
  return {
    plugins: [vue()],
    build: { target: ['chrome90', 'edge90', 'firefox88', 'safari14'] },
    server: { host: '127.0.0.1', proxy },
    preview: { host: '127.0.0.1', proxy },
  }
})
