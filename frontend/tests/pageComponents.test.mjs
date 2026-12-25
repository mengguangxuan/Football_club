import test from 'node:test'
import assert from 'node:assert/strict'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { load } from './modules.mjs'

const { ConversationPanel } = await load('pages/dressingRoom/components/ConversationPanel.tsx')
const { TrainingPlan } = await load('pages/training/components/TrainingPlan.tsx')
const { TeamReview } = await load('pages/matchAnalysis/components/TeamReview.tsx')
const render = (view, props) => renderToStaticMarkup(createElement(view, props))

test('goal map uses the attacking view and separates crossing from closest approach', async () => {
  const { GoalMap } = await load('pages/matchAnalysis/components/GoalMap.tsx')
  const detail = { participants: [], events: [] }
  const goals = [{ side: 1, ms: 62000, offset: 1.2, height: 1.8, keeper: 'GK',
    keeperOffset: -1, depth: 2, gap: 0.29, nearHeight: 1.55 }]
  const html = render(GoalMap, { review: { goals }, detail })
  assert.match(html, /右 1.20 米，高 1.80 米/)
  assert.match(html, /GK 在左 1.00 米/)
  assert.match(html, /水平距离 0.29 米，球高 1.55 米/)
  assert.equal(render(GoalMap, { review: { goals: [] }, detail }), '')
})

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

test('finished match summary and analysis share the same report with different detail', async () => {
  const { Comparison } = await load('pages/matchAnalysis/components/Comparison.tsx')
  const review = {
    report: { teamIds: ['h', 'a'], halfTime: { homeGoals: 1, awayGoals: 0 }, statistics: {} },
    sides: [1, 2].map((shots) => ({ team: { shots }, movement: {} })),
  }
  const teams = [
    { id: 'h', name: '主队' },
    { id: 'a', name: '客队' },
  ]
  const compact = render(Comparison, { review, teams, compact: true })
  assert.match(compact, /主队.*全场统计.*客队/)
  assert.match(compact, /半场 1 : 0/)
  assert.doesNotMatch(compact, /防守与纪律/)
  const full = render(Comparison, { review, teams })
  assert.match(full, /进攻与传球/)
  assert.match(full, /防守与纪律/)
  assert.doesNotMatch(full, /NaN|Infinity/)
})

test('the situation controls distinguish attacking, defending and loose balls', async () => {
  const { SceneControls } = await load('pages/tactics/components/SceneControls.tsx')
  const { initialConditions } = await load('pages/tactics/functions/scene')
  const view = (side) => render(SceneControls, {
    conditions: { ...initialConditions, side }, players: new Map([['a', 'B 费']]), change() {},
  })
  const open = view('Ours')
  assert.match(open, /领先.*平局.*落后/)
  assert.match(open, /转换进攻.*阵地进攻.*假设持球人.*传球在途.*B 费/)
  assert.match(open, /左路.*中路.*右路/)
  assert.match(view('Theirs'), /转换防守.*阵地防守.*对方持球状态.*已确认持球人/)
  assert.doesNotMatch(view('Theirs'), /B 费/)
  assert.doesNotMatch(view('Disputed'), /攻防阶段|持球人/)
})
