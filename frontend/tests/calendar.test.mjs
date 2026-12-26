import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'
const { calendarTarget } = await load('layouts/calendarTarget')
const now = '2026-12-04T00:00:00.000Z'
const game = { kickoff: '2026-12-04T00:40:00.000Z', state: { Scheduled: {} } }
const session = { endsAt: '2026-12-04T00:02:00.000Z', state: { Scheduled: {} } }

test('Shanghai calendar respects the day boundary and never moves back', () => {
  const target = (choice, from = now) => calendarTarget(from, choice, undefined, []).until
  assert.equal(target('tomorrow'), '2026-12-05T00:00:00.000Z')
  assert.equal(target('afternoon'), '2026-12-04T06:00:00.000Z')
  assert.equal(target('afternoon', '2026-12-04T15:59Z'), '2026-12-05T06:00:00.000Z')
  assert.equal(target('hour', '2026-12-04T15:59Z'), '2026-12-04T16:59:00.000Z')
  assert.equal(target('practice'), '2026-12-04T00:05:00.000Z')
  assert.throws(() => target('event'))
})

test('training and kickoff interrupt both activities and calendar jumps', () => {
  for (const choice of ['hour', 'event', 'match', 'tomorrow', 'practice', {until: game.kickoff}])
    assert.equal(calendarTarget(now, choice, game, [session]).until, session.endsAt)
  assert.equal(calendarTarget(now, 'hour', game, [{ ...session, state: { Completed: {} } }]).until, game.kickoff)
  assert.throws(() => calendarTarget(game.kickoff, 'hour', game, []))
  assert.throws(() => calendarTarget(now, 'hour', {...game, state: {Playing:{}}}, []))
})
