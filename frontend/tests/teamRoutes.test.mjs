import test from 'node:test'
import assert from 'node:assert/strict'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { load } from './modules.mjs'

const { shotRoutes } = await load('pages/matchAnalysis/functions/shotRoutes')
const { TeamReview } = await load('pages/matchAnalysis/components/TeamReview.tsx')
const start = { xMeters: -38, yMeters: -2, matchMs: 1000 }
const movement = {
  shotAttempts: [{ start, result: 'Goal', shooter: 0 }, { start: { ...start, matchMs: 3000 }, result: 'OffTarget', shooter: 0 }],
  passes: [
    { start, finish: { xMeters: -45, yMeters: -1 }, passer: 0, receiver: 1, result: 'Completed' },
    { start, finish: null, passer: 0, result: 'Out' },
  ],
  turnovers: [{ loss: start, recovery: start, lostBy: 0, recoveredBy: 0 }],
}
const review = {
  report: { teamIds: ['a', 'b'], squads: [['x'], ['y', 'z']] },
  sides: [{ movement: {} }, { movement, team: {}, entries: [] }],
  goals: [{ side: 1, offset: -1.46, ms: 2800 }],
}
const goal = { teamId: 'b', credit: { ScoredBy: { athleteId: 'y' } } }
const detail = { participants: [], events: [{ clock: { matchTimeMs: 2800 }, fact: { Goal: goal } }] }

test('away shots face right and preserve the scorer-relative crossing offset', () => {
  const [scored, missed] = shotRoutes(review, detail, 1)
  assert.ok(scored.start.x > 80)
  assert.equal(scored.end.x, 100)
  assert.ok(scored.end.y < 50)
  assert.equal(missed.end, undefined)
})
test('do not link a shot to an own goal, a later shot or a missing crossing', () => {
  for (const goals of [[], [{ side: 1, ms: 3600, offset: 0 }]]) {
    assert.equal(shotRoutes({ ...review, goals }, detail, 1)[0].end, undefined)
  }
  const own = { ...goal, credit: { OwnGoalBy: { athleteId: 'x' } } }
  const events = [{ clock: { matchTimeMs: 2800 }, fact: { Goal: own } }]
  assert.equal(shotRoutes(review, { ...detail, events }, 1)[0].end, undefined)
})
test('team review draws arrows for two shots and one located pass, no turnover map', () => {
  const html = renderToStaticMarkup(createElement(TeamReview, { detail, review, side: 1, shotsOnly: false }))
  assert.equal((html.match(/<line /g) ?? []).length, 3)
  assert.equal((html.match(/stroke-dasharray/g) ?? []).length, 1)
  assert.match(html, /短虚线仅指向球门/)
  assert.match(html, /传球路线/)
  assert.match(html, /夺回/)
  assert.doesNotMatch(html.split('失权后续')[1], /二维球场/)
})
