import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'

const { assignSlot } = await load('pages/squad/functions/assignSlot')
const { playerRows } = await load('pages/matchAnalysis/functions/playerRows')
const { localInput } = await load('pages/training/functions/trainingTime')
const tactic = { formation: { slots: [{ id: 'left' }, { id: 'right' }] } }
const starters = [
  { slotId: 'left', athleteId: 'a' },
  { slotId: 'right', athleteId: 'b' },
]

test('switching starters preserves slot order and leaves the draft untouched', () => {
  const initial = { starters, substitutes: ['c'] }
  const next = assignSlot(initial, tactic, 'right', 'a')
  assert.deepEqual(
    next.starters.map((s) => s.athleteId),
    ['b', 'a'],
  )
  assert.deepEqual(next.substitutes, ['c'])
  assert.equal(initial.starters[0].athleteId, 'a')
})

test('a full bench accepts a displaced starter only when a place opens', () => {
  const initial = { starters, substitutes: Array.from({ length: 12 }, (_, i) => String(i)) }
  assert.deepEqual(assignSlot(initial, tactic, 'left', 'outside').substitutes, initial.substitutes)
  const next = assignSlot(initial, tactic, 'left', '1')
  assert.equal(next.substitutes.length, 12)
  assert.equal(next.substitutes.includes('1'), false)
  assert.equal(next.substitutes.at(-1), 'a')
})

test('training time crosses midnight in Shanghai independent of local time zone', () => {
  assert.equal(localInput('2026-12-31T15:00:00Z', 3), '2027-01-01T02:00')
})

test('player sort keeps unused substitutes last in both directions', () => {
  const side = {
    entries: [
      { id: 'unused', index: 0 },
      { id: 'a', index: 1, stats: { playedMs: 60000 } },
      { id: 'c', index: 2, stats: { playedMs: 0 } },
    ],
    movement: { turnovers: [{ lostBy: 1 }] },
  }
  const detail = {
    openingPlans: [{ lineup: { starters } }],
    playerStates: [{ athleteId: 'a', status: { Withdrawn: {} } }],
  }
  const sorted = (direction) => playerRows(side, detail, { column: 0, direction })
  assert.deepEqual(
    sorted(1).map((row) => row.id),
    ['c', 'a', 'unused'],
  )
  assert.deepEqual(
    sorted(-1).map((row) => row.status),
    ['首发 · 下场', '替补', '未上场'],
  )
  assert.equal(sorted(-1)[0].values.at(-1), 1)
})
