import test from 'node:test'
import assert from 'node:assert/strict'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { load } from './modules.mjs'

const { MatchUseList } = await load('pages/tactics/components/MatchUseList.tsx')
const { kickoffRange } = await load('pages/tactics/functions/kickoffRange')
const tactic = { tacticId: 'wide', version: 2 }
const next = { ...tactic, version: 3 }
const zero = { matchTimeMs: 0, sequence: 0 }
const half = { matchTimeMs: 2700000, sequence: 15 }
const period = { tactic, from: zero, until: half, active: true }
function render(...usages) {
  const rows = usages.map((usage, i) => ({
    matchId: 'match-' + i, home: 'opponent', away: 'mine', kickoff: '2026-12-31T17:00:00Z', usage,
  }))
  return renderToStaticMarkup(createElement(MatchUseList, {
    teamId: 'mine', rows, teams: [{ id: 'opponent', name: '客场对手' }],
  }))
}

test('Shanghai date inputs include the entire last day and allow open ends', () => {
  assert.deepEqual(kickoffRange('2026-12-31', '2026-12-31'),
    { from: '2026-12-30T16:00:00.000Z', until: '2026-12-31T16:00:00.000Z' })
  assert.deepEqual(kickoffRange('', ''), { from: undefined, until: undefined })
  assert.equal(kickoffRange('', '2028-02-29').until, '2028-02-29T16:00:00.000Z')
  assert.equal(kickoffRange('2027-01-01', '2026-12-31'), null)
  assert.equal(kickoffRange('bad', ''), null)
})

test('registration, pending-only and missing details do not count as confirmed games', () => {
  const html = render({ Registered: { tactic } }, { Played: { phase: 'HalfTime', intervals: [], pending: next } },
    { NoDetail: {} })
  assert.match(html, /已核实生效 0 场.*缺少详情 1 场/)
  assert.match(html, /V2 已报名，尚未开球/)
  assert.match(html, /V3 调整待确认/)
  assert.match(html, /无法核实战术版本/)
  assert.match(html, /2027年1月1日.*客场对 客场对手/)
  assert.doesNotMatch(html, /当前生效/)
})

test('switches within one game keep precise clock order and count the fixture once', () => {
  const html = render({ Played: { phase: '2ndHalf', pending: null, intervals: [
    { ...period, active: false },
    { tactic: next, from: half, until: { ...half, sequence: 16 }, active: false },
    { ...period, from: { ...half, sequence: 16 }, until: { matchTimeMs: 2700025, sequence: 16 } },
  ] } })
  assert.match(html, /已核实生效 1 场/)
  assert.match(html, /事件 15 至 16/)
  assert.match(html, /45:00.025/)
  assert.equal(html.match(/当前生效/g).length, 1)
})
