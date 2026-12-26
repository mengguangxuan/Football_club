import test from 'node:test'
import assert from 'node:assert/strict'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { load } from './modules.mjs'

const { adoptItems, selectProposals } = await load('pages/tactics/functions/translation')
const { ProposalReview } = await load('pages/tactics/components/ProposalReview.tsx')

const team = { Everyone: {} }
const pass = {
  target: team, tendency: 'Often', score: null,
  instruction: { WithBall: { action: 'ThroughBall', phase: 'Transition' } },
}
const run = {
  target: team, tendency: 'Often', score: null,
  instruction: { Support: {
    action: { Run: { kind: 'RunInBehind' } },
    when: { phase: 'Transition', self: { side: null, within: null }, carrier: null },
  } },
}
const pair = {
  source: '反击多直塞，最多两人打身后。',
  translation: { Proposed: {
    name: '直塞配合', explanation: '直塞与前插一起执行', rules: [pass, run],
    runLimits: [{ group: team, kind: 'RunInBehind', maximum: 2 }],
  } },
}
const cap = {
  source: '不许套边',
  translation: { Proposed: {
    name: '限制套边', explanation: '全队禁止套边前插', rules: [],
    runLimits: [{ group: team, kind: 'Overlap', maximum: 0 }],
  } },
}
const unresolved = [
  { source: '回撤保护中卫', translation: { Unsupported: { requirements: ['缺少保护动作', '无法指定保护对象'] } } },
  { source: '让他多传中', translation: { NeedsClarification: { question: '哪名球员传中？' } } },
  { source: '前场围抢', translation: { Unverified: {} } },
]
const items = [pair, ...unresolved, cap]
const render = (items, selected = selectProposals(items), disabled = false) =>
  renderToStaticMarkup(createElement(ProposalReview, { items, selected, roster: [], disabled }))

test('only complete proposals are selected and each becomes an independent draft entry', () => {
  const selected = selectProposals(items)
  assert.deepEqual(selected, [true, false, false, false, true])
  const { entries, remaining } = adoptItems(items, selected)
  assert.deepEqual(remaining, unresolved)
  assert.deepEqual(entries.map(({ instruction }) => instruction), [pair.source, cap.source])
  assert.ok(entries[0].id && entries[1].id && entries[0].id !== entries[1].id)
  assert.deepEqual(entries[0].rules, [pass, run])
  assert.deepEqual(entries[0].runLimits, pair.translation.Proposed.runLimits)
  assert.equal(entries[1].runLimits[0].maximum, 0)
})

test('partial adoption retains all other quotes and feedback in order for a second pass', () => {
  const first = adoptItems(items, [false, true, true, true, true])
  assert.deepEqual(first.entries.map(e => e.name), ['限制套边'])
  assert.deepEqual(first.remaining, [pair, ...unresolved])
  assert.equal(first.instruction, '反击多直塞，最多两人打身后。\n回撤保护中卫\n让他多传中\n前场围抢')
  const second = adoptItems(first.remaining, [true, false, false, false])
  assert.deepEqual(second.entries.map(e => e.name), ['直塞配合'])
  assert.deepEqual(second.remaining, unresolved)
  assert.deepEqual(adoptItems(items, []).remaining, items)
  assert.equal(adoptItems([pair], [true]).instruction, '')
})

test('identical quotes do not share selection or draft IDs', () => {
  const repeated = [pair, pair]
  const { entries, remaining } = adoptItems(repeated, [false, true])
  assert.equal(entries.length, 1)
  assert.deepEqual(remaining, [pair])
  assert.notEqual(entries[0].id, adoptItems(remaining, [true]).entries[0].id)
})

test('review groups coordinated rules and running limits under one checkbox, with each exact quote', () => {
  const html = render(items)
  assert.match(html, /共 5 项 · 可采纳 2 项.*已选 2 项/)
  assert.equal(html.match(/type="checkbox"/g).length, 2)
  assert.equal(html.match(/checked=""/g).length, 2)
  for (const item of items) assert.ok(html.includes('「' + item.source + '」'))
  const [firstGroup] = html.split('</label>')
  assert.match(firstGroup, /aria-label="反击多直塞，最多两人打身后。".*直塞配合.*直塞与前插一起执行/)
  assert.match(firstGroup, /转换进攻.*多直塞.*多打身后.*打身后最多 2 人/)
  assert.match(html, /套边前插最多 0 人.*加入草稿.*取消/)
  assert.match(render(items, items.map(() => false)), /已选 0 项.*<button[^>]*disabled=""[^>]*>加入草稿/)
  assert.match(render(items, selectProposals(items), true), /<input[^>]*disabled="".*<button[^>]*disabled=""[^>]*>加入草稿/)
})

test('unresolved requests retain distinct explanations and cannot be adopted', () => {
  const html = render(unresolved)
  assert.match(html, /暂不支持.*缺少保护动作.*无法指定保护对象/)
  assert.match(html, /需要澄清.*哪名球员传中？/)
  assert.match(html, /未通过校验.*修改原话.*重新生成/)
  assert.doesNotMatch(html, /checkbox|加入草稿/)
})
