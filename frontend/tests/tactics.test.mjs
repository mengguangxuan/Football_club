import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'
const { assignmentSummary, describe, reviewProblems, playerAdvice, situationSummary } = await load('pages/tactics/functions/review')

const { initialConditions, toScene } = await load('pages/tactics/functions/scene')
const { arrange, updateSlot, dragPoint, boundedPoint } = await load('pages/tactics/functions/formation')

test('the coach sees who needs the ball, which rule conflicts and why someone cannot take a task', () => {
  const pair = { id: 'legacy', name: '直塞打身后', rules: [
    { target: { Players: { ids: ['bruno'] } }, instruction: { WithBall: { action: 'ThroughBall', phase: null } } },
    { target: { Players: { ids: ['cunha'] } }, tendency: 'Often', score: null,
      instruction: { Support: { action: { Run: { kind: 'RunInBehind' } },
        when: { self: {}, carrier: { who: { Players: { ids: ['bruno'] } }, minimums: [] } } } } },
  ] }
  const roster = [{ id: 'bruno', profile: { name: 'B 费' } }, { id: 'cunha', profile: { name: '库尼亚' } }]
  const rule = { entryId: pair.id, index: 1 }
  assert.match(describe(pair.rules[1], roster), /B 费持球.*库尼亚.*打身后/)
  const run = { rule, player: 'cunha', action: 'RunInBehind' }
  const board = { preferences: [], constraints: [], evaluations: [{ ...run, status: 'Missed', reasons: ['carrier'] }] }
  assert.match(situationSummary(board, roster)[0], /库尼亚.*打身后.*条件不满足.*持球队友/)
  const limit = { limit: { kind: run.action }, members: ['cunha'], prohibited: true }
  const preference = { ...run, tendency: 'Often', overridden: [] }
  assert.match(situationSummary({ preferences: [preference], constraints: [limit],
    evaluations: [{ ...run, status: 'Matched', reasons: [] }] }, roster)[0], /条件满足.*限额禁止启动/)
  assert.match(reviewProblems([{ ConflictingRules: { first: rule, second: rule } }], [pair]), /直塞打身后.*第 2 条/)
  const candidates = { eligible: [], unavailable: [{ Substitute: { player: 'cunha' } }] }
  assert.match(assignmentSummary({ Executor: { rule, candidates } }, [pair], roster), /暂无合格人选.*库尼亚是替补/)
  const shortfalls = [{ player: 'bruno', attribute: 'ShortPass', actual: 0.8, required: 0.9 }]
  assert.match(assignmentSummary({ Carrier: { rule, candidates: { eligible: [], unavailable: [] }, shortfalls } },
    [pair], roster), /B 费的短传 0.8，要求至少 0.9/)
})

test('4-2-3-1 keeps the same slots, turns one central midfielder into a ten and leaves the other deep', () => {
  const roles = ['Goalkeeper', 'FullBack', 'CentreBack', 'CentreBack', 'FullBack', 'DefensiveMidfield',
    'CentralMidfield', 'CentralMidfield', 'Winger', 'Winger', 'Striker']
  const lanes = [50, 13, 36, 64, 87, 50, 35, 65, 12, 88, 50]
  const base = { slots: roles.map((position, i) => ({ id: 'p' + i, position, point: { x: 20, y: lanes[i] } })) }
  const opening = arrange(base, '4-3-3')
  const next = arrange(opening, '4-2-3-1')
  assert.deepEqual(next.slots.map(s => s.id), base.slots.map(s => s.id))
  assert.deepEqual(next.slots.map(s => s.position), roles.with(6, 'AttackingMidfield'))
  assert.equal(next.slots[5].point.x, next.slots[7].point.x)
  assert.ok(next.slots[6].point.x > next.slots[7].point.x)
  assert.equal(opening.slots[6].position, 'CentralMidfield')
  assert.deepEqual(arrange(next, '4-2-3-1'), next)
  assert.deepEqual(arrange(next, '4-3-3'), opening)
  const moved = updateSlot(next, 'p6', { point: { x: 22, y: 12 } })
  assert.equal(moved.slots[6].position, 'AttackingMidfield')
  assert.deepEqual(updateSlot(moved, 'p6', { position: 'FullBack' }).slots[6].point, { x: 22, y: 12 })
  const swapped = { slots: [...next.slots].reverse() }
  assert.deepEqual(arrange(swapped, '4-2-3-1'), swapped)
})

test('pointer motion uses the white lines, allows the full pitch and never leaves the board', () => {
  const start = { x: 20, y: 50 }
  const bounds = { width: 800, height: 400 }
  assert.deepEqual(dragPoint(start, 80, -40, bounds, 50), { x: 25, y: 60 })
  assert.deepEqual(dragPoint(start, -80, -40, bounds, 100), { x: 30, y: 40 })
  assert.deepEqual(dragPoint(start, 900, -600, bounds, 50), { x: 50, y: 100 })
  assert.deepEqual(dragPoint(start, -900, 600, bounds, 100), { x: 0, y: 0 })
  assert.deepEqual(boundedPoint(81.234, 12.58, 100), { x: 81.2, y: 12.6 })
})

test('situation preserves unknown, loose ball, transition, settled play and opponent possession separately', () => {
  const lineup = [{ athleteId: 'bruno', slotId: 's7' }]
  const make = (patch) => toScene({ ...initialConditions, ...patch }, lineup)
  const holder = { Player: { id: 'bruno' } }
  assert.deepEqual(make({ holder, lane: 'Right', phase: 'Settled', score: 'Trailing' }), {
    score: 'Trailing', possession: { Ours: { phase: 'Settled', holder } }, ballLane: 'Right', distances: [],
  })
  assert.deepEqual(make({ holder: { Player: { id: 'missing' } } }).possession.Ours.holder, { Unknown: {} })
  assert.deepEqual(make({ holder: { InFlight: {} } }).possession.Ours.holder, { InFlight: {} })
  for (const confirmed of [true, false, null]) {
    assert.deepEqual(make({ side: 'Theirs', confirmed, holder }).possession,
      { Theirs: { phase: 'Transition', confirmedHolder: confirmed } })
  }
  for (const side of ['Disputed', 'Unknown']) {
    assert.deepEqual(make({ side, score: null, lane: null, holder }),
      { score: null, possession: { [side]: {} }, ballLane: null, distances: [] })
  }
})

test('individual distances include zero and decimal metres, omit blanks and exclude absent players', () => {
  const starters = ['a', 'b', 'c'].map((athleteId) => ({ athleteId }))
  const make = (a) => toScene({ ...initialConditions, distances: { a, b: '0', c: ' ', other: '10' } }, starters)
  assert.deepEqual(make('8.25').distances, [{ player: 'a', metres: 8.25 }, { player: 'b', metres: 0 }])
  for (const bad of ['-1', 'Infinity', 'NaN', '7m']) assert.equal(make(bad), null)
})

test('the pitch shows only resolved tendencies and respects zero running limits', () => {
  const press = { player: 'a', action: 'Press', tendency: 'Rarely' }
  const run = { player: 'a', action: 'RunInBehind', tendency: 'Often' }
  const result = { preferences: [press, run, { ...press, player: 'b' }, { ...run, tendency: null }], constraints: [] }
  assert.deepEqual(playerAdvice(result, 'a'), ['↓逼抢', '↑打身后'])
  result.constraints.push({ prohibited: true, members: ['a'], limit: { kind: 'RunInBehind' } })
  assert.deepEqual(playerAdvice(result, 'a'), ['↓逼抢'])
})
