import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'
const { plans, adjust, valid } = await load('pages/matchCentre/functions/plans')
const { scheduledGames } = await load('layouts/advanceCalendar')
const { routeOf, matchPath } = await load('navigation')
const starters = Array.from({ length: 11 }, (_, i) => ({ slotId: String(i), athleteId: 'p' + i }))
const tactic = { id: 'A', version: 1, formation: { slots: starters.map((s) => ({ id: s.slotId })) } }
const lineup = { starters, substitutes: ['b', 'c'] }
const plan = { teamId: 'home', tactic, lineup }
test('opening registrations require available distinct players', () => {
  const ids = starters.map((p) => p.athleteId).concat('b', 'c')
  assert.ok(valid(tactic, lineup, ids))
  assert.ok(!valid(tactic, { ...lineup, substitutes: ['p0'] }, ids))
  assert.ok(!valid(tactic, lineup, ids.slice(1)))
})
test('dismissed slots remain vacant across tactical versions', () => {
  const data = plans(
    {
      openingPlans: [plan],
      pending: [],
      events: [],
      playerStates: [{ athleteId: 'p1', status: { Dismissed: {} } }],
    },
    'home',
  )
  const updated = adjust(plan, { ...tactic, version: 2 }, data.starters, data.substitutes, 'p2', 'b')
  assert.deepEqual(updated.lineup.substitutes, ['c'])
  assert.equal(updated.lineup.starters.length, 10)
  assert.deepEqual(updated.lineup.starters[1], { slotId: '2', athleteId: 'b' })
})
test('calendar deduplicates and stops before own kickoff', () => {
  const row = { id: 'a', home: 'x', away: 'y', state: { Scheduled: {} }, kickoff: '2026-12-01' }
  assert.deepEqual(scheduledGames([row, row], 'z', '2026-12-02'), [row])
  assert.throws(() => scheduledGames([row], 'x', '2026-12-02'))
  assert.deepEqual(scheduledGames([row], 'x', row.kickoff), [])
})
test('deep link preserves match identity, revision and view', () => {
  const route = routeOf(matchPath('m/1') + '/analysis?revision=4&view=team')
  assert.equal(route.id, 'm/1')
  assert.equal(route.params.get('revision'), '4')
  assert.ok(route.analysis)
})

test('live positions follow IDs and duplicate timestamps use the confirmed lineup', async () => {
  const { positionAt, clockText } = await load('pages/matchCentre/functions/watch')
  const frame = (matchTimeMs, ids, x) => ({
    clock: { matchTimeMs },
    ball: { x, y: 50 },
    players: ids.map((athleteId, i) => ({ athleteId, point: { x, y: i * 10 } })),
  })
  const frames = [frame(0, ['a', 'b'], 0), frame(1000, ['b', 'a'], 20), frame(1000, ['b', 'c'], 20)]
  assert.deepEqual(positionAt(frames, 500).players[0].point, { x: 10, y: 5 })
  assert.equal(positionAt(frames, 500).ball.x, 10)
  assert.equal(positionAt(frames, 1000).players[1].athleteId, 'c')
  assert.equal(positionAt([], 500), undefined)
  assert.equal(clockText(2700000), '45:00')
})
