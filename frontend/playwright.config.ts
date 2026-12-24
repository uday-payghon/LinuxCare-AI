import { existsSync } from 'node:fs'
import { resolve } from 'node:path'
import { defineConfig } from '@playwright/test'

const envFile = resolve(import.meta.dirname, '../.env')
if (existsSync(envFile)) process.loadEnvFile(envFile)

const port = Number(process.env.LINUXCARE_API_PORT || 8080)

export default defineConfig({
  testDir: './e2e',
  timeout: 75_000,
  workers: 1,
  outputDir: '../.local/browser-test',
  use: {
    baseURL: `http://127.0.0.1:${port}`,
    channel: process.env.LINUXCARE_BROWSER_CHANNEL || undefined,
    screenshot: 'off',
    trace: 'off',
    video: 'off',
  },
})
