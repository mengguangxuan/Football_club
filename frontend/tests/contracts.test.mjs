import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync, readdirSync } from 'node:fs'
import { join } from 'node:path'

const files = (path) => readdirSync(path, { recursive: true }).map((name) => name.replaceAll('\\', '/'))
const read = (file) => readFileSync(file, 'utf8')
test('each public Scala message has exactly one client in its owning service', () => {
  const root = '../backend/src/main/scala/services'
  const routes = files(root)
    .filter((name) => name.endsWith('Routes.scala'))
    .flatMap((name) =>
      [...read(join(root, name)).matchAll(/(?:APIRoute(?:\.withErrors)?|DeferredRoute(?:\.(?:read|query))?)\[(\w+)Message[,\]]/g)].map(
        ([, message]) => name.split('/')[0] + '/' + message,
      ),
    )
  const clients = files('src/apis')
    .filter((name) => name.endsWith('.ts'))
    .map((file) => {
      const [, message] = read('src/apis/' + file).match(/super\('(\w+)Message'/) ?? []
      assert.equal(file, file.split('/')[0] + '/' + message + 'Api.ts')
      return file.slice(0, -6)
    })
  assert.deepEqual(clients.sort(), routes.sort())
  assert.equal(new Set(clients).size, routes.length)
})
test('public objects keep Scala names and owners', () => {
  const filesTS = files('src/objects').filter((name) => name.endsWith('.ts'))
  for (const file of filesTS) {
    const scala = file.replace('/', '/objects/').replace(/\.ts$/, '.scala')
    const name = file.split('/').pop().slice(0, -3)
    assert.ok(read('../backend/src/main/scala/services/' + scala).includes(name))
    assert.match(read('src/objects/' + file), new RegExp('export (interface|type) ' + name + '\\b'))
  }
})
