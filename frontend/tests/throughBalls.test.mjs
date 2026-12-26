import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'

const { throughBalls } = await load('pages/matchAnalysis/functions/throughBalls')
const { PlayerDetail } = await load('pages/matchAnalysis/components/PlayerDetail.tsx')
const pass = { passer: 5, throughBall: true, throughTarget: 9, start: { xMeters: 1, yMeters: 2 } }
const movement = {
  throughBallsRecorded: true,
  passes: [
    { ...pass, result: 'Completed', receiver: 9, keyPass: true, assist: true, finish: { xMeters: 15, yMeters: 3 } },
    { ...pass, result: 'OpponentControl' },
    { ...pass, result: 'Completed', receiver: 10 },
    { ...pass, result: 'Unresolved' },
    { ...pass, result: 'Out', passer: 6 },
    { passer: 5, throughBall: false, result: 'Completed', receiver: 9 },
  ],
}
test('through balls separate intended and actual receivers and exclude unresolved attempts from rates', () => {
  const data = throughBalls(movement, 5)
  assert.equal(data.attempts.length, 4)
  assert.equal(data.completed, 2)
  assert.equal(data.success, 200 / 3)
  assert.deepEqual(data.targets.get(9), { attempts: 4, received: 1 })
  assert.equal(data.shots, 1)
  assert.equal(data.assists, 1)
  assert.equal(throughBalls(movement).attempts.length, 5)
  assert.equal(throughBalls(movement, 7).success, undefined)
  assert.equal(throughBalls(movement, 7).attempts.length, 0)
  assert.equal(throughBalls({ passes: [] }), undefined)
})
test('player view shows target, actual receiver and map, hides filter for older reports', () => {
  const render = movement => renderToStaticMarkup(createElement(PlayerDetail, {
    stats: {}, movement, selected: 5, side: 0, name: i => '球员' + i,
  }))
  const html = render(movement)
  for (const text of ['本方半场 0 · 对方半场 4', '只看直塞', '传球路线', '直塞 → 球员9', '接球 球员10', '66.7%']) assert.ok(html.includes(text))
  const old = render({ passes: [] })
  assert.match(old, /本场未采集/)
  assert.doesNotMatch(old, /只看直塞/)
})
