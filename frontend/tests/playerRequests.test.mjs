import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'

const { inbox, resultText } = await load('pages/dressingRoom/functions/requests')
const { relationshipLabel } = await load('pages/dressingRoom/functions/labels')

test('inbox separates pending answers, unfulfilled commitments and resolved requests', () => {
  const rows = ['Broken', 'Waiting', 'Promised', 'Withdrawn', 'Cancelled'].map(status => ({ status }))
  const { waiting, promised, history } = inbox(rows)
  assert.deepEqual(waiting, [rows[1]])
  assert.deepEqual(promised, [rows[2]])
  assert.deepEqual(history, [rows[0], rows[3], rows[4]])
})

test('a promise displays eligible games and best single game, including a failed threshold', () => {
  assert.match(resultText({ status: 'Broken', checked: ['a', 'b'], bestMs: 1799999, scoreChange: -15 }),
    /未兑现 · 已核验 2\/2 场 · 单场最长 29 分钟 · 关系 -15/)
  assert.match(resultText({ status: 'Fulfilled', checked: ['c'], bestMs: 1800000, scoreChange: 10 }), /关系 \+10/)
  assert.equal(relationshipLabel(0), '关系分 0')
  assert.equal(relationshipLabel(-20), '关系分 -20')
  assert.equal(relationshipLabel(5), '关系分 +5')
})
