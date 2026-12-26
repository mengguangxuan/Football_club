import { test } from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'

const { scoreAt, goalImpact, goalBetween } = await load('pages/matchCentre/functions/scoring')
const { withShots } = await load('pages/matchCentre/functions/shotReview')
const { mesh } = await load('ui/pitch/GoalNet.tsx')
const detail = {
  participants: [{id:'p', profile:{name:'前锋'}}],
  events: [
    {clock:{matchTimeMs:1100, sequence:1}, fact:{Shot:{teamId:'a', shooter:'p'}}},
    {clock:{matchTimeMs:2150, sequence:2}, fact:{Goal:{teamId:'a',credit:{ScoredBy:{athleteId:'p'}}}}},
    {clock:{matchTimeMs:30000, sequence:3}, fact:{Goal:{teamId:'b',credit:{OwnGoalBy:{athleteId:'p'}}}}},
  ],
}
test('shot and goal are distinct, score changes at the goal even when playback skips its tick', () => {
  assert.equal(scoreAt(detail, 'a', 1099).last, undefined)
  assert.equal(scoreAt(detail, 'a', 2149).score, '0 : 0')
  assert.equal(scoreAt(detail, 'a', 2149).last.goal, false)
  assert.equal(scoreAt(detail, 'a', 2150).score, '1 : 0')
  assert.equal(goalBetween(detail, 2000, 3000), detail.events[1])
  assert.equal(goalBetween(detail, 2150, 3000), undefined)
  assert.equal(scoreAt(detail, 'a', 30000).score, '1 : 1')
  assert.equal(scoreAt(detail, 'a', 30000).last.name, '前锋（乌龙）')
})
test('the ball near the line locates the net, without filling footage gaps', () => {
  const frames = [{clock:{matchTimeMs:2000}, ball:{x:1,y:50}}]
  assert.equal(goalImpact(frames, 2150, true).side, 'left')
  assert.equal(goalImpact(frames, 30000, true), undefined)
  assert.notEqual(mesh(0,.5), mesh(20,.5))
  assert.ok(!mesh(24,.15).includes('NaN'))
})
test('old report supplies missing attempts without fabricating goals or duplicating shots', () => {
  const review = {report:{teamIds:['a'], squads:[['p']]}, sides:[{movement:{shotAttempts:[
    {shooter:0,start:{matchMs:1100},result:'Goal'},
    {shooter:0,start:{matchMs:8000},result:'OffTarget'},
  ]}}]}
  const merged = withShots(detail, review)
  assert.equal(merged.detail.events.length, 4)
  assert.equal(merged.outcomes.get('8000/p'), '射偏')
  assert.equal(merged.outcomes.has('1100/p'), false)
  assert.equal(scoreAt(merged.detail, 'a', 8100).score,'1 : 0')
  assert.equal(detail.events.length, 3)
})
