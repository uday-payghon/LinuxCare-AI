import assert from 'node:assert/strict'
import test from 'node:test'
import { createApi } from '../.test/api.js'
import { formatSize, percent } from '../.test/metrics.js'

test('formats live usage and unconfigured swap with the selected units', () => {
  assert.equal(percent({ usedBytes: 20, totalBytes: 80 }), 25)
  assert.equal(percent({ usedBytes: 0, totalBytes: 0 }), 0)
  assert.equal(formatSize(1024 ** 3, 'binary'), '1.0 GiB')
  assert.equal(formatSize(1000 ** 3, 'decimal'), '1.0 GB')
})

test('authenticates history requests and passes through request cancellation', async () => {
  const controller = new AbortController()
  const api = createApi('fixture', async (path, init) => {
    assert.equal(path, '/api/history?minutes=60')
    assert.equal(init.headers.Authorization, 'fixture')
    assert.equal(init.signal, controller.signal)
    return Response.json([{ cpu: 20 }])
  })
  assert.deepEqual(await api.history(60, controller.signal), [{ cpu: 20 }])
})

test('presents authentication and agent availability failures', async () => {
  const unauthorized = createApi('fixture', async () => Response.json({}, { status: 401 }))
  await assert.rejects(unauthorized.overview(), /Check your username and password/)
  const offline = createApi('fixture', async () => Response.json({ detail: 'Agent offline' }, { status: 503 }))
  await assert.rejects(offline.packages(), /Agent offline/)
})

test('requests a CSRF token and keeps provider use opt-in', async () => {
  const paths = []
  const api = createApi('fixture', async (path, init) => {
    paths.push(path)
    if (path === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'csrf-fixture' })
    assert.equal(init.credentials, 'same-origin')
    assert.equal(init.headers['X-CSRF-TOKEN'], 'csrf-fixture')
    assert.deepEqual(JSON.parse(init.body), { question: 'disk full', useProvider: false })
    return Response.json({ mode: 'offline', text: 'Check storage.', sources: ['Storage.md'] })
  })
  assert.equal((await api.ask('disk full', false)).mode, 'offline')
  assert.deepEqual(paths, ['/api/csrf', '/api/assistant'])
})
