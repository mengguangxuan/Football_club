import test from 'node:test'
import assert from 'node:assert/strict'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { load } from './modules.mjs'

const { AdviceList } = await load('pages/squad/components/LineupAdvice.tsx')
const { DepthList } = await load('ui/career/SquadDepthPanel.tsx')
const { Suitability } = await load('ui/career/Suitability.tsx')
const render = (component, props) => renderToStaticMarkup(createElement(component, props))
const roster = [{ id: 'a', profile: { name: '甲' } }, { id: 'b', profile: { name: '乙' } }]
const fit = { athleteId: 'a', position: 'CentralMidfield', proficiency: 85, score: 84, attributes: [['ShortPass', 0.81]] }
const slots = [{ id: 'm', position: 'CentralMidfield' }, { id: 'w', position: 'Winger' }]

test('a locked player and an empty seat remain visible in a partial recommendation', () => {
  const starters = [{ athleteId: 'a', slotId: 'm' }]
  const result = { starterFits: [fit], vacancies: ['w'], lineup: { starters, substitutes: ['b'] } }
  const html = render(AdviceList, { result, tactic: { formation: { slots } }, roster, locked: starters })
  assert.match(html, /已锁定.*甲.*适配 84.*短传 81/)
  assert.match(html, /边锋.*空缺，需手动补位/)
  assert.match(html, /替补 1 人 · 乙/)
})

test('candidate counts and simultaneous coverage stay separate', () => {
  const depth = {
    assessments: [fit], covered: 1, vacancies: ['w'],
    slots: slots.map(s => ({ slotId: s.id, position: s.position, candidates: ['a'], assigned: s.id === 'm' ? 'a' : null })),
  }
  const html = render(DepthList, { depth, roster })
  assert.match(html, /可同时覆盖 1 \/ 2 席/)
  assert.match(html, /人选已覆盖其他位置/)
})

test('missing proficiency and a recorded zero have different explanations', () => {
  assert.match(render(Suitability, { fit: { ...fit, score: null, proficiency: null } }), /位置未记录/)
  assert.match(render(Suitability, { fit: { ...fit, score: 0, proficiency: 0 } }), /熟练度 0/)
})
