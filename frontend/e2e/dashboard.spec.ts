import { expect, test } from '@playwright/test'

test('sign in and verify every dashboard page against the running agent', async ({ page, request }) => {
  const username = process.env.LINUXCARE_USERNAME || 'operator'
  const password = process.env.LINUXCARE_PASSWORD
  if (!password) throw new Error('Set LINUXCARE_PASSWORD for the live dashboard test.')

  const overview = await request.get('/api/overview', {
    headers: { Authorization: 'Basic ' + Buffer.from(`${username}:${password}`).toString('base64') },
  })
  expect(overview.ok()).toBe(true)
  const payload = await overview.json()
  expect(payload.agentStatus).toBe('online')
  expect(payload.snapshot.host.hostname.length).toBeGreaterThan(0)
  expect(payload.snapshot.ram.totalBytes).toBeGreaterThan(0)

  await page.goto('/', { waitUntil: 'domcontentloaded' })
  await expect(page.getByRole('heading', { name: 'Operator sign-in' })).toBeVisible()
  await page.getByLabel('Username').fill(username)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Sign in', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Overview', exact: true })).toBeVisible()
  await expect(page.getByRole('status')).toHaveText('online')
  await expect(page.locator('canvas')).toHaveCount(4)
  await expect(page.getByRole('heading', { name: 'Diagnostic findings' })).toBeVisible()

  async function open(name: string) {
    await page.getByRole('navigation').getByRole('button', { name, exact: true }).click()
    await expect(page.getByRole('heading', { name, exact: true })).toBeVisible()
  }

  await open('Resources')
  await page.getByLabel('Time range').selectOption('60')
  await expect(page.getByRole('img', { name: 'CPU utilization over the last 60 minutes' })).toBeVisible()
  await open('Processes')
  await expect(page.locator('tbody tr').first()).toBeVisible()
  await page.getByLabel('Sort by').selectOption('memoryPercent')
  await page.getByLabel('Filter processes').fill('fixture-no-such-process')
  await expect(page.getByText('No matching processes.')).toBeVisible()
  await open('Packages')
  await expect(page.getByRole('heading', { name: 'Package inventory' })).toBeVisible()
  await expect(page.getByText(/installed$/)).toBeVisible()
  await page.getByLabel('Filter packages').fill('fixture-no-such-package')
  await expect(page.getByText(/No matching packages|supported package manager/)).toBeVisible()
  await open('Diagnostics')
  await expect(page.getByRole('heading', { name: 'Diagnostic findings' })).toBeVisible()
  await open('Assistant')
  await page.getByLabel('Describe the system symptom').fill('What should I check when the disk is full?')
  await page.getByRole('button', { name: 'Get guidance' }).click()
  await expect(page.getByRole('heading', { name: 'Offline guidance' })).toBeVisible()
  await open('Activity')
  await expect(page.getByText('Troubleshooting guidance requested (offline)').first()).toBeVisible()
  await open('Settings')
  await expect(page.getByText('Every 5s')).toBeVisible()
  await page.getByLabel('Storage units').selectOption('decimal')
  await page.getByLabel('Dashboard refresh').selectOption('15')
  await expect(page.getByRole('link', { name: /OpenAPI schema/ })).toBeVisible()

  await page.setViewportSize({ width: 390, height: 844 })
  await open('Overview')
  await expect(page.getByRole('heading', { name: 'Resource utilization' })).toBeVisible()
  expect(await page.locator('body').evaluate(element => element.scrollWidth)).toBeLessThanOrEqual(390)
  await page.getByRole('button', { name: 'Sign out' }).click()
  await expect(page.getByRole('heading', { name: 'Operator sign-in' })).toBeVisible()
})
