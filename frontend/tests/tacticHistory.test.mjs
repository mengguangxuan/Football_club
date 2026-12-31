import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'

const { compareTactics } = await load('pages/tactics/functions/compareTactics')
const target = { Players: { ids: ['a', 'b'] } }
const rule = { target, instruction: { WithBall: { action: 'Cross', phase: null } }, tendency: 'Often', score: null }
const limit = { group: target, kind: 'Overlap', maximum: 2 }
const entry = { id: 'wide', name: '边路', instruction: '多传中', rules: [rule], runLimits: [limit] }
const second = { ...entry, id: 'repeat', name: '接应', runLimits: [{ ...limit, maximum: 3 }] }
const base = {
  id: 'home', version: 1, entries: [entry, second], instructions: { defenseWidth: 0.7, dribbleOffensiveness: 0.5 },
  formation: { slots: [{ id: 's1', position: 'FullBack', point: { x: 20, y: 10 } }] },
}
const diff = (patch) => compareTactics(base, { ...base, version: 2, ...patch }, [])

test('a new version alone, a rename and a reorder have distinct results', () => {
  assert.deepEqual(diff({}), { formation: [], settings: [], entries: [], rules: [], limits: [] })
  const renamed = diff({ entries: [{ ...entry, name: '左路' }, second] })
  assert.deepEqual(renamed.entries, ['改名「边路」→「左路」'])
  const reordered = diff({ entries: [second, entry] })
  assert.match(reordered.entries[0], /顺序/)
  for (const result of [renamed, reordered]) {
    assert.deepEqual(result.rules, [])
    assert.deepEqual(result.limits, [])
  }
})

test('duplicate rules and a looser cap do not change the combined directives', () => {
  const removed = diff({ entries: [entry] })
  assert.deepEqual(removed.entries, ['移除「接应」'])
  assert.deepEqual(removed.rules, [])
  assert.deepEqual(removed.limits, [])
  const reordered = { Players: { ids: ['b', 'a'] } }
  const same = diff({ entries: [{ ...entry, rules: [{ ...rule, target: reordered }],
    runLimits: [{ ...limit, group: reordered }] }, second] })
  assert.deepEqual(same, diff({}))
  assert.deepEqual(target.Players.ids, ['a', 'b'])
})

test('tendency and strictest cap changes show both values, conditions change rule identity', () => {
  const changed = diff({ entries: [{ ...second, rules: [{ ...rule, tendency: 'Rarely' }] }] })
  assert.equal(changed.rules.length, 1)
  assert.match(changed.rules[0], /多传中.*→.*少传中/)
  assert.match(changed.limits[0], /最多 2 人.*→.*最多 3 人/)
  const conditional = diff({ entries: [{ ...entry, rules: [{ ...rule, score: 'Trailing' }] }] })
  assert.match(conditional.rules[0], /移除/)
  assert.match(conditional.rules[1], /新增.*落后/)
})

test('formation points and less visible team settings are independently compared', () => {
  const changed = diff({
    formation: { slots: [{ id: 's1', position: 'Winger', point: { x: 65, y: 10 } }] },
    instructions: { ...base.instructions, dribbleOffensiveness: 0.8 },
  })
  assert.match(changed.formation[0], /边后卫.*20.*→.*边锋.*65/)
  assert.deepEqual(changed.settings, ['向前盘带倾向 · 50% → 80%'])
  assert.deepEqual(changed.entries, [])
  assert.deepEqual(diff({ id: 'other' }).entries, ['移除「边路」', '移除「接应」', '新增「边路」', '新增「接应」'])
})
