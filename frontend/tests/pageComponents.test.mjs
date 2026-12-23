import test from 'node:test'
import assert from 'node:assert/strict'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { load } from './modules.mjs'

const { ConversationPanel } = await load('pages/dressingRoom/components/ConversationPanel.tsx')
const { TrainingPlan } = await load('pages/training/components/TrainingPlan.tsx')
const { TeamReview } = await load('pages/matchAnalysis/components/TeamReview.tsx')
const render = (view, props) => renderToStaticMarkup(createElement(view, props))

test('only active contacts have message and recording forms', () => {
  const contact = { name: 'Lin', athleteId: 'a', team: 't', history: [], busy: false }
  const active = render(ConversationPanel, { ...contact, canTalk: true })
  assert.match(active, /给Lin发消息/)
  assert.match(active, /补录已有谈话/)
  assert.doesNotMatch(render(ConversationPanel, { ...contact, canTalk: false }), /<form/)
})
test('training editor and history share roster and date without mixing selection state', () => {
  const view = render(TrainingPlan, {
    at: { instant: '2026-12-04T00:00:00Z' },
    games: [],
    sessions: [],
    roster: [{ id: 'a', profile: { name: 'Lin' } }],
    team: 't',
    busy: false,
  })
  assert.match(view, /2026-12-04T11:00/)
  assert.match(view, /Lin/)
  assert.match(view, /计划和已完成的训练/)
})
test('turnover evidence resolves the opposing recovery and linked shot against the correct squad', () => {
  const loss = {
    lostBy: 0,
    recoveredBy: 0,
    opponentPhase: 3,
    shotsAgainst: 1,
    cause: 'FailedPass',
    loss: { xMeters: 1, yMeters: 2 },
  }
  const review = {
    report: { squads: [['home'], ['away']] },
    sides: [
      { entries: [], team: {}, movement: { turnovers: [loss] } },
      { movement: { shotAttempts: [{ phaseIndex: 3, shooter: 0 }] } },
    ],
  }
  const html = render(TeamReview, { review, side: 0, detail: { participants: [] }, shotsOnly: true })
  assert.match(html, /失权 home/)
  assert.match(html, /夺回 away/)
  assert.match(html, /射门 away/)
})
