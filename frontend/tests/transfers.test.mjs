import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'
const { filterPlayers, peers } = await load('pages/transfers/functions/market')
const { priceLabel, valuation } = await load('pages/transfers/functions/valuation')
const { quote, rounds, releasedOnSale } = await load('pages/transfers/functions/budget')

const player = (id, name, club, speed, ...positions) => ({
  id, club: { id: club }, attributes: { physical_velocity: speed },
  profile: { name, positions: positions.map(position => ({ position })) },
})
const own = player('1', 'Alex', 'home', .99, 'Striker')
const defender = player('2', 'Sam', 'home', .5, 'FullBack')
const target = player('3', 'Díaz', 'away', .8, 'Winger', 'FullBack')
const rival = player('4', 'Diaz', 'other', .9, 'Winger')
const rows = (tab, name = '', club = '', position = '') =>
  filterPlayers([own, defender, target, rival], 'home', tab, ['1', '3'], name, club, position, 'physical_velocity')

test('market separates signings, local shortlist and departures, sorted by chosen skill', () => {
  assert.deepEqual(rows('market'), [rival, target])
  assert.deepEqual(rows('saved'), [target])
  assert.deepEqual(rows('outgoing'), [own, defender])
})
test('search handles accents, team and secondary positions together', () => {
  assert.deepEqual(rows('market', ' DIAZ ', 'away', 'FullBack'), [target])
  assert.deepEqual(rows('market', 'diaz', 'other', 'FullBack'), [])
})
test('comparison prioritizes shared positions and excludes self', () => {
  assert.deepEqual(peers(target, [own, defender, target]), [defender, own])
})

test('reference values follow the player ID and keep the actual valuation date', () => {
  assert.deepEqual(valuation('api-football-1460'), { transfermarktId: 433177, eur: 110000000, date: '2026-06-03' })
  assert.equal(priceLabel('api-football-1460'), '€1.1亿')
  assert.equal(priceLabel('api-football-1485'), '€3,500万')
  assert.equal(priceLabel('unknown'), '暂无估值')
})
test('missing valuations sort last in either direction', () => {
  const high = player('api-football-1100', 'Haaland', 'city', .9)
  const low = player('api-football-1460', 'Saka', 'arsenal', .8)
  const sorted = sort => filterPlayers([target, high, low], 'home', 'market', [], '', '', '', sort)
  assert.deepEqual(sorted('affordable'), [low, high, target])
  assert.deepEqual(sorted('expensive'), [high, low, target])
})

test('transfer preview uses buyer funds, sale share and explicit unpriced fee', () => {
  const state = { budgets: [{ teamId: 'home', availableEur: 35000000 }], salePercent: 80, unpricedFeeEur: 1000000 }
  assert.deepEqual(quote(state, 'api-football-1485', 'home'),
    { fee: 35000000, credit: 28000000, shortfall: 0, available: 35000000 })
  assert.equal(quote(state, 'api-football-1460', 'home').shortfall, 75000000)
  assert.equal(quote(state, 'unknown', 'home').credit, 800000)
})

test('agreed fee overrides valuation and a move invalidates earlier rounds', () => {
  const deal = { athleteId: '3', buyer: 'home', seller: 'away', priceEur: 1200000, status: 'Accepted', revision: 4 }
  const state = { budgets: [{ teamId: 'home', availableEur: 1300000 }], salePercent: 80,
    decisions: [{ Transfer: deal }], payments: [] }
  assert.equal(quote(state, '3', 'home', deal.priceEur).fee, 1200000)
  assert.deepEqual(rounds(state, 'home', 'away', '3'), [deal])
  assert.deepEqual(rounds(state, 'home', 'other', '3'), [])
  state.payments.push({ revision: 5, athleteId: '3' })
  assert.deepEqual(rounds(state, 'home', 'away', '3'), [])
})

test('conditional grant counts gross sales after approval and unlocks once', () => {
  const sale = revision => ({ revision, seller: 'home', feeEur: 500000 })
  const state = { payments: [sale(1), sale(3)], decisions: [
    { Budget: { teamId: 'home', revision: 2, conditional: true, grantedEur: 1000000 } },
  ] }
  assert.equal(releasedOnSale(state, 'home', 499999), 0)
  assert.equal(releasedOnSale(state, 'home', 500000), 1000000)
  state.payments.push(sale(4))
  assert.equal(releasedOnSale(state, 'home', 500000), 0)
})
