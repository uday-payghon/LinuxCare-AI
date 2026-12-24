import { createServer } from 'node:http'
import { readFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import type { AddressInfo } from 'node:net'
import { expect, test } from '@playwright/test'

const resources = {
  '/': ['index.html', 'text/html'],
  '/style.css': ['style.css', 'text/css'],
  '/demo.js': ['demo.js', 'text/javascript'],
} as const

test('the separate demo works with synthetic data and cannot fetch telemetry', async ({ page }) => {
  const server = createServer(async (request, response) => {
    const key = request.url as keyof typeof resources
    if (!Object.hasOwn(resources, key)) {
      response.writeHead(404).end()
      return
    }
    const [file, type] = resources[key]
    response.writeHead(200, { 'Content-Type': type })
    response.end(await readFile(resolve(import.meta.dirname, '../../demo', file)))
  })
  await new Promise<void>((ready, fail) => {
    server.once('error', fail)
    server.listen(0, '127.0.0.1', ready)
  })
  try {
    const origin = `http://127.0.0.1:${(server.address() as AddressInfo).port}`
    const appRequests: string[] = []
    page.on('request', request => appRequests.push(request.url()))
    await page.goto(origin)
    await expect(page.getByText('Simulated data')).toBeVisible()
    await page.getByRole('button', { name: /Disk/ }).click()
    await expect(page.getByRole('img', { name: 'Simulated Disk trend over 15 minutes' })).toBeVisible()
    await page.getByRole('button', { name: 'Diagnostics' }).click()
    await page.getByRole('button', { name: 'See storage guidance' }).click()
    await expect(page.getByRole('heading', { name: /root disk is full/ })).toBeVisible()
    expect(await page.evaluate(() => fetch('/api/overview').then(() => true, () => false))).toBe(false)
    expect(appRequests.every(url => url.startsWith(origin + '/') && !url.includes('/api/'))).toBe(true)
    await page.setViewportSize({ width: 390, height: 844 })
    expect(await page.locator('body').evaluate(element => element.scrollWidth)).toBeLessThanOrEqual(390)
  } finally {
    server.close()
  }
})
