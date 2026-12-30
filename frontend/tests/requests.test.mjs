import test from 'node:test'
import assert from 'node:assert/strict'
import { readdirSync } from 'node:fs'
import { load } from './modules.mjs'
test('each API posts to its public message route and sends the payload without a wrapper', async (t) => {
  const original = globalThis.sessionStorage
  Object.defineProperty(globalThis, 'sessionStorage', {
    value: { getItem: () => 'sample' },
    configurable: true,
  })
  t.after(() => Object.defineProperty(globalThis, 'sessionStorage', { value: original, configurable: true }))
  const request = t.mock.method(globalThis, 'fetch', async () => Response.json(false))
  for (const file of readdirSync('src/apis', { recursive: true }).filter((f) => f.endsWith('.ts'))) {
    const path = file.replaceAll('\\', '/').slice(0, -3)
    const name = path.split('/')[1]
    const api = (await load('apis/' + path))[name]
    const payload =
      name === 'AdvanceMatchApi'
        ? {
            write: { worldId: 'test', operationId: 'one', expectedRevision: 9 },
            matchId: 'game',
            targetMs: 5400000,
            confirmWindow: undefined,
            recordPlayback: false,
          }
        : {}
    const message = name === 'ListClubsApi' ? new api() : new api(payload)
    assert.equal(await message.send(), false)
    const [url, init] = request.mock.calls.at(-1).arguments
    assert.equal(url, '/api/' + name.slice(0, -3).toLowerCase())
    assert.equal(init.method, 'POST')
    assert.equal(init.headers.Authorization, 'Bearer sample')
    assert.equal(init.body, JSON.stringify(payload))
  }
})
