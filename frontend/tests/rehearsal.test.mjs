import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { load } from './modules.mjs'

const { pointAt, actionOf, isPass, sceneLabels } = await load('pages/tactics/functions/rehearsal')
const { toScene, fromScene } = await load('pages/tactics/functions/scene')
const { RehearsalPitch } = await load('pages/tactics/components/RehearsalPitch.tsx')
const start = { x: 30, y: 50 }
const via = { x: 45, y: 20 }
const end = { x: 60, y: 30 }
const path = { start, via, end, startMs: 1000, endMs: 3000, player: 'p',
  instruction: { WithBall: { action: 'ThroughBall', phase: null } } }
const scene = { score: 'Level', possession: { Ours: { phase: 'Transition', holder: { Player: { id: 'p' } } } },
  ballLane: 'Centre', distances: [] }
const assignments = [{ slotId: 'mid', athleteId: 'p' }]

test('interpolate actual quadratic points and distinguish ball from ball carrier', () => {
  assert.deepEqual(pointAt(path, 0), start)
  assert.deepEqual(pointAt(path, 2000), { x: 45, y: 30 })
  assert.deepEqual(pointAt(path, 4200), end)
  assert.equal(isPass(path), true)
  assert.equal(isPass({ ...path, instruction: { WithBall: { action: 'Dribble' } } }), false)
  assert.equal(actionOf({ Support: { action: { Run: { kind: 'DropDeep' } } } }), 'DropDeep')
  assert.equal(actionOf({ Support: { action: { StayWide: {} } } }), 'StayWide')
})

test('take discovered examples back to the condition editor without changing possession', () => {
  for (const s of [scene, { ...scene, possession: { Theirs: { phase: 'Settled', confirmedHolder: true } },
    distances: [{ player: 'p', metres: 4.5 }] }, { ...scene, possession: { Disputed: {} } }]) {
    assert.deepEqual(toScene(fromScene(s), assignments), s)
  }
  assert.deepEqual(sceneLabels(scene, () => '中场'), ['转换进攻', '中场 持球', '平局', '中路'])
})

test('pass leaves the marker at its origin while dribble carries the marker', () => {
  const board = { assignments, draft: { formation: { slots: [{ id: 'mid', point: start, position: 'CentralMidfield' }] } } }
  const pitch = (p) => renderToStaticMarkup(createElement(RehearsalPitch, {
    scene, board, roster: [], result: { ball: start, paths: [p] }, time: 4000, highlight: null,
  }))
  assert.match(pitch(path), /translate\(360,417.2\)/)
  assert.match(pitch(path), /stroke-dasharray="9 10"/)
  assert.doesNotMatch(pitch({ ...path, instruction: { WithBall: { action: 'Dribble' } } }), /translate\(360,417.2\)/)
})
