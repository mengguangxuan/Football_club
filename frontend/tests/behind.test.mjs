import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'
const { behindPair, behindEntry } = await load('pages/tactics/functions/behind')
const { assignmentSummary, describe, reviewProblems, situationSummary } = await load('pages/tactics/functions/review')

test('the runner responds to the selected passer and the pair survives a reload', () => {
  const pair = behindEntry('bruno', 'cunha')
  const [pass, run] = pair.rules
  assert.equal(pass.instruction.WithBall.action, 'ThroughBall')
  assert.deepEqual(run.instruction.Support.when.carrier.who, pass.target)
  assert.equal(run.instruction.Support.action.Run.kind, 'RunInBehind')
  assert.deepEqual(behindPair(JSON.parse(JSON.stringify([{ id: 'other' }, pair]))),
    { passer: 'bruno', runner: 'cunha' })
  assert.deepEqual(behindPair([]), { passer: '', runner: '' })
})

test('the coach sees who needs the ball, which rule conflicts and why someone cannot take a task', () => {
  const pair = behindEntry('bruno', 'cunha')
  const roster = [{ id: 'bruno', profile: { name: 'B 费' } }, { id: 'cunha', profile: { name: '库尼亚' } }]
  const rule = { entryId: pair.id, index: 1 }
  assert.match(describe(pair.rules[1], roster), /B 费持球.*库尼亚.*打身后/)
  const run = { rule, player: 'cunha', action: 'RunInBehind' }
  const board = { preferences: [], constraints: [], evaluations: [{ ...run, status: 'Missed', reasons: ['carrier'] }] }
  assert.match(situationSummary(board, roster)[0], /库尼亚.*打身后.*条件不满足.*持球队友/)
  const limit = { limit: { kind: run.action }, members: ['cunha'], prohibited: true }
  const preference = { ...run, tendency: 'Often', overridden: [] }
  assert.match(situationSummary({ preferences: [preference], constraints: [limit],
    evaluations: [{ ...run, status: 'Matched', reasons: [] }] }, roster)[0], /条件满足.*限额禁止启动/)
  assert.match(reviewProblems([{ ConflictingRules: { first: rule, second: rule } }], [pair]), /直塞打身后.*第 2 条/)
  const candidates = { eligible: [], unavailable: [{ Substitute: { player: 'cunha' } }] }
  assert.match(assignmentSummary({ Executor: { rule, candidates } }, [pair], roster), /暂无合格人选.*库尼亚是替补/)
  const shortfalls = [{ player: 'bruno', attribute: 'ShortPass', actual: 0.8, required: 0.9 }]
  assert.match(assignmentSummary({ Carrier: { rule, candidates: { eligible: [], unavailable: [] }, shortfalls } },
    [pair], roster), /B 费的短传 0.8，要求至少 0.9/)
})
