import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { load } from './modules.mjs'

const { actionOf, sceneLabels } = await load('pages/tactics/functions/rehearsal')
const { toScene, fromScene } = await load('pages/tactics/functions/scene')
const { defaultScene, initialStage, initialFrame, frameAt, stageEdit, setupFor, playerIds } =
  await load('pages/tactics/functions/staging')
const { RehearsalPitch } = await load('pages/tactics/components/RehearsalPitch.tsx')
const roles = ['Goalkeeper', 'FullBack', 'CentreBack', 'CentreBack', 'FullBack', 'DefensiveMidfield',
  'CentralMidfield', 'CentralMidfield', 'Winger', 'Winger', 'Striker']
const slots = roles.map((position, i) => ({ id: 's' + i, position,
  point: { x: [3,21,18,18,21,29,36,36,43,43,49][i], y: [50,13,36,64,87,50,35,65,12,88,50][i] } }))
const assignments = slots.map((s, i) => ({ slotId: s.id, athleteId: 'p' + i })).reverse()
const board = { assignments, draft: { formation: { slots }, entries: [] } }
const ids = playerIds(board)
const scene = defaultScene(board)
const stage = initialStage(board, scene)
const first = initialFrame(stage, ids)
const second = { ...first, ms: 100, players: first.players.map((p) => ({ ...p, x: p.x + .5 })),
  opponents: first.opponents.map((p) => ({ ...p, x: p.x - .5 })),
  owner: -1, holder: -1, height: 1.11, ball: { x: 31, y: 56 } }
const frames = [first, second]

test('round-trip discovery and phase changes through the condition editor', () => {
  for (const s of [scene, { ...scene, possession: { Theirs: { phase: 'Settled', confirmedHolder: true } },
    distances: [{ player: 'p5', metres: 4.5 }] }, { ...scene, possession: { Disputed: {} } }]) {
    assert.deepEqual(toScene(fromScene(s), assignments), s)
  }
  assert.deepEqual(sceneLabels(stage.scene, () => '中场'), ['转换进攻', '中场 持球', '平局', '中路'])
  assert.equal(actionOf({ Support: { action: { Run: { kind: 'DropDeep' } } } }), 'DropDeep')
})

test('both runs share physical positions and seed, using lineup slot order', () => {
  const withRules = setupFor(stage, true)
  assert.deepEqual({ ...withRules, useDirectives: false }, setupFor(stage, false))
  assert.equal(withRules.players.length, 11)
  assert.equal(withRules.opponents.length, 11)
  assert.equal(ids[first.holder], 'p5')
  assert.equal(first.owner, 0)
  assert.deepEqual(first.ball, slots[5].point)
  assert.equal(first.opponents[0].x, 97)
  const advanced = stageEdit(board, stage, frames, 0, { kind: 'advance' })
  assert.equal(advanced.formation.slots[10].point.x, 80)
  assert.ok(advanced.opponents[2].x > 80)
  assert.equal(slots[10].point.x, 49)
})

test('only interpolate between observed samples and keep the observed loose ball', () => {
  const middle = frameAt(frames, 50)
  assert.deepEqual(middle.ball, { x: 30, y: 53 })
  assert.equal(middle.players[2].x, 18.25)
  assert.equal(middle.opponents[2].x, 81.75)
  assert.ok(Math.abs(middle.height - .61) < 1e-6)
  assert.equal(middle.owner, 0)
  assert.equal(frameAt(frames, 200).owner, -1)
  const next = stageEdit(board, stage, frames, 100, { kind: 'move', marker: { side: 1, index: 2 }, point: { x: 65, y: 20 } })
  assert.deepEqual(next.scene.possession, { Unknown: {} })
  assert.equal(initialFrame(next, ids).owner, -1)
  assert.equal(next.opponents[2].x, 65)
  assert.equal(next.formation.slots[10].point.x, 49.5)
  assert.deepEqual(next.velocities[13], { x: 0, y: 0 })
  assert.deepEqual(next.velocities[10], { x: 5.5, y: 0 })
  assert.equal(slots[10].point.x, 49)
})

test('choose either side as holder and move the ball with them, independent of the opening board', () => {
  const next = stageEdit(board, stage, frames, 100, { kind: 'holder', marker: { side: 1, index: 7 } })
  const saved = initialStage(board, next.scene, next)
  const start = initialFrame(saved, ids)
  assert.deepEqual([start.owner, start.holder], [1, 7])
  assert.deepEqual(start.ball, second.opponents[7])
  const moved = stageEdit(board, saved, [start], 0, { kind: 'move', marker: { side: 1, index: 7 }, point: { x: 50, y: 12 } })
  assert.equal(moved.scene.ballLane, 'Left')
  assert.equal(moved.scene.distances.length, 11)
  const ours = stageEdit(board, moved, [initialFrame(moved, ids)], 0, { kind: 'holder', marker: { side: 0, index: 8 } })
  assert.equal(ours.scene.possession.Ours.holder.Player.id, 'p8')
  assert.equal(ours.opponentHolder, null)
  assert.equal(ours.scene.distances[8].metres, 0)
})

test('pitch includes all players and trails of both teams and ball', () => {
  const pitch = renderToStaticMarkup(createElement(RehearsalPitch, {
    board, roster: [], frames, frame: second, highlight: null, locked: false,
  }))
  assert.equal(pitch.match(/role="button"/g).length, 22)
  assert.equal(pitch.match(/<polyline/g).length, 23)
  assert.match(pitch, /陪练 11/)
})

test('practice shirts use the selected player and preserve large pointer targets', () => {
  const roster = [{ id: 'p9', profile: { name: 'Cunha' }, shirt: { athleteId: 'p9', number: 10, assigned: false } }]
  const pitch = renderToStaticMarkup(createElement(RehearsalPitch, {
    board, roster, frames, frame: first, highlight: null, locked: false,
  }))
  assert.match(pitch, /aria-label="10 · Cunha · 边锋"/)
  assert.match(pitch, />10<\/text>/)
  assert.equal(pitch.match(/r="22" fill="transparent"/g).length, 22)
  assert.equal(pitch.match(/r="9.5" fill="#ff9b8d"/g).length, 11)
})
