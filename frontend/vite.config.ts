import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

const target = process.env.LINUXCARE_PROXY_TARGET || 'http://127.0.0.1:8080'
const proxy = { '/api': target, '/openapi.json': target }

export default defineConfig({
  plugins: [react()],
  server: { host: '127.0.0.1', port: 5173, strictPort: true, proxy },
  preview: { host: '127.0.0.1', port: 4173, strictPort: true, proxy },
})
