import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'
const { passRate, crossRate, consequences } = await load('pages/matchAnalysis/functions/metrics')
const { heat, project } = await load('pages/matchAnalysis/functions/pitch')
const { readReport } = await load('pages/matchAnalysis/functions/readReport')
test('pending passes excluded and missing samples distinct from zero', () => {
  assert.equal(passRate({ passing: { completed: 20, failed: 5, unresolved: 1 } }), 80)
  assert.equal(passRate({ passing: { completed: 0, failed: 0 } }), undefined)
  assert.equal(crossRate({ passContext: { crosses: { completed: 0, attempts: 2, unresolved: 1 } } }), 0)
  assert.deepEqual(consequences({ turnovers: [{ shotsAgainst: 1 }, { shotsAgainst: 2 }] }), {
    count: 2,
    shots: 3,
  })
})
test('away coordinates rotate, heat is already oriented and weighted', () => {
  assert.deepEqual(project({ xMeters: 55, yMeters: 36 }, 1), { x: 0, y: 100 })
  const a = Array(60).fill(0),
    b = [...a]
  a[0] = 1
  b[59] = 3
  assert.equal(
    heat([
      { samples: 1, heat: a },
      { samples: 3, heat: b },
    ])[0],
    0.25,
  )
})
test('frozen squad index identifies late entrant and opposing recovery', () => {
  const score = { homeGoals: 1, awayGoals: 0 }
  const game = { id: 'm', home: 'a', away: 'b', state: { Finished: { result: score } } }
  const teams = [0, 1].map((side) => ({
    side,
    movement: {
      network: [],
      passes: [],
      shotAttempts: [],
      turnovers: side ? [{ lostBy: 0, recoveredBy: 1 }] : [],
    },
  }))
  const report = {
    schemaVersion: 9,
    rulesVersion: 11,
    revision: 8,
    matchId: 'm',
    teamIds: ['a', 'b'],
    squads: [['a0', 'a1'], ['b0']],
    score,
    halfTime: score,
    statistics: {
      coverage: { shots: 'complete' },
      teams,
      players: [{ side: 0, squadIndex: 1, playedMs: 0 }],
    },
  }
  const { entries } = readReport(report, game, 8).sides[0]
  assert.equal(entries[0].stats, undefined)
  assert.equal(entries[1].stats.playedMs, 0)
  assert.deepEqual(readReport(report, game, 8).goals, [])
  const goal = { side: 0, matchMs: 6000, offsetMeters: -3.4, heightMeters: 0.8, keeper: 0 }
  report.statistics.goalCrossings = [goal]
  report.statistics.coverage.goalCrossings = 'complete'
  const [crossing] = readReport(report, game, 8).goals
  assert.equal(crossing.keeper, 'b0')
  assert.equal(crossing.gap, undefined)
  assert.equal(crossing.offset, -3.4)
  for (const bad of [{ side: 1 }, { heightMeters: -1 }, { offsetMeters: 4 }, { keeper: 1 }]) {
    report.statistics.goalCrossings = [{ ...goal, ...bad }]
    assert.throws(() => readReport(report, game, 8))
  }
  report.statistics.goalCrossings = [goal]
  assert.throws(() => readReport(report, game, 7))
  assert.throws(() => readReport({ ...report, rulesVersion: 12 }, game, 8))
  teams[1].movement.turnovers[0].recoveredBy = 2
  assert.throws(() => readReport(report, game, 8))
})

test('report times keep minute boundaries and distinguish absent data', async () => {
  const { matchClock, seconds, label } = await load('pages/matchAnalysis/functions/labels')
  assert.equal(matchClock(2699999), '44:59')
  assert.equal(matchClock(2700000), '45:00')
  assert.equal(seconds(null), '未采集')
  assert.equal(label('Unresolved'), '未决')
})

test('full time comparison keeps side order, missing counts and resolved denominators', async () => {
  const { comparison } = await load('pages/matchAnalysis/functions/comparison')
  const sides = [
    {
      team: {
        controlledMs: 300,
        passing: { completed: 3, failed: 1, unresolved: 6 },
        shooting: { held: 2, parried: 1 },
        defense: { won: 0, lost: 0 },
      },
      movement: {},
    },
    { team: { controlledMs: 100, shooting: { held: 2 }, shots: 0 }, movement: {} },
  ]
  const stats = Object.values(comparison({ sides })).flat()
  const values = (label) => stats.find((row) => row.label === label).texts
  assert.deepEqual(values('控球率'), ['75%', '25%'])
  assert.deepEqual(values('传球成功率'), ['75%', '—'])
  assert.deepEqual(values('门将扑救'), ['3', '未采集'])
  assert.deepEqual(values('射门'), ['未采集', '0'])
  assert.equal(values('地面对抗成功率')[0], '—')
  assert.equal(values('已判定传球')[0], '4')
})
