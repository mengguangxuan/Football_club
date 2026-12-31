import test from 'node:test'
import assert from 'node:assert/strict'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { load } from './modules.mjs'

const { appearanceLabel, duration, rotationWindow, sampleSize } = await load('pages/squad/functions/rotation')
const { SharedSummary } = await load('pages/squad/components/RotationPanel.tsx')
const shared = (knownGames) => renderToStaticMarkup(createElement(SharedSummary, {
  result: { sharedMs: 0, intervals: [], missingGames: 1, outsideSquad: 2, knownGames },
}))

test('a known zero is distinct from missing or ineligible games', () => {
  assert.match(shared(1), /共同在场 0 分/)
  assert.match(shared(0), /暂无可核实/)
  assert.equal(sampleSize({ starts: 1, substituteEntries: 2, unused: 3, notRegistered: 4, missing: 2, outsideSquad: 1 }), 10)
  const game = { members: ['x'], players: null }
  assert.equal(appearanceLabel(game, 'y'), '当时未在队')
  assert.match(appearanceLabel(game, 'x'), /无个人记录/)
  assert.equal(appearanceLabel({ ...game, players: [] }, 'x'), '在队未报名')
})

test('entry at the final tick and a dismissal have distinct captions', () => {
  const label = p => appearanceLabel({ members: ['x'], players: [{ athleteId: 'x', status: {}, ...p }] }, 'x')
  assert.equal(label({ enteredMs: null }), '替补未上')
  assert.equal(label({ enteredMs: 5400000, playedMs: 0 }), '替补登场 · 0 分')
  assert.match(label({ enteredMs: 0, playedMs: 61000, started: true, status: { Dismissed: {} } }), /首发 · 1 分 1 秒 · 红牌/)
  assert.equal(duration(800), '800 毫秒')
})

test('recent period includes the requested instant and remains stable across calendar dates', () => {
  assert.deepEqual(rotationWindow('2026-01-01T00:00:00Z', 14),
    { from: '2025-12-18T00:00:00.000Z', until: '2026-01-01T00:00:00.001Z' })
})
