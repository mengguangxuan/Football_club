import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'
const { behindPair, behindEntry } = await load('pages/tactics/functions/behind')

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
