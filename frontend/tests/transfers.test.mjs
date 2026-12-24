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

test('league follows current club, combines with shortlist and resets to all leagues', () => {
  const spanish = { ...target, club: { id: 'market-541', marketLeague: 'LaLiga' } }
  const filter = (league, tab = 'market', club = '') => filterPlayers(
    [own, spanish, rival], 'home', tab, ['3'], 'diaz', club, 'Winger', 'physical_velocity', league)
  assert.deepEqual(filter('LaLiga', 'saved'), [spanish])
  assert.deepEqual(filter('PremierLeague'), [rival])
  assert.deepEqual(filter('LaLiga', 'market', 'other'), [])
  assert.deepEqual(filter(''), [rival, spanish])
})

test('market covers all five leagues with unique valuation links', async () => {
  const { readFile } = await import('node:fs/promises')
  const prices = JSON.parse(await readFile(new URL('../src/pages/transfers/marketValues.json', import.meta.url)))
  const totals = JSON.parse(await readFile(new URL('../../backend/src/main/resources/market-squads.json', import.meta.url)))
  assert.equal(Object.keys(totals).length, 76)
  assert.ok(Object.values(totals).every(n => Number.isSafeInteger(n) && n > 0))
  assert.equal(Object.keys(prices).length, 2394)
  assert.equal(new Set(Object.values(prices).map(p => p.transfermarktId)).size, 2394)
  assert.equal(valuation('api-football-653').eur, 4000000)
})

test('assistant leaves an unaffordable bid blank and explains sale proceeds', async () => {
  const { advice } = await load('pages/transfers/functions/advice')
  const ask = { status: 'Asking', priceEur: 92000000, offerEur: null }
  const guide = advice(ask, 79057800, 80000000, 80)
  assert.equal(guide.bid, null)
  assert.equal(guide.target, 80000000)
  assert.match(guide.short, /942,200/)
  assert.match(guide.short, /1,177,750/)
  assert.equal(advice(ask, 85000000, 80000000, 80).bid, 80000000)
})

test('assistant adjusts after counter and rejection without exceeding the ask', async () => {
  const { advice, offerNote } = await load('pages/transfers/functions/advice')
  const counter = { status: 'Counter', priceEur: 86000000, offerEur: 80000000 }
  assert.equal(advice(counter, 90000000, 80000000, 80).bid, 83000000)
  assert.equal(advice({ ...counter, status: 'Rejected', offerEur: 100 }, 90000000, 80000000, 80).bid, 80000000)
  assert.match(offerNote(counter, 80000000, 90000000), /没有加价/)
  assert.match(offerNote(counter, 86000000, 90000000), /接受/)
  assert.equal(advice(undefined, 0, 0, 80).bid, null)
})

test('market uses the seller’s Chinese name and preserves unknown clubs', async () => {
  const { marketClub } = await load('pages/transfers/functions/clubNames')
  const { readFile } = await import('node:fs/promises')
  const totals = JSON.parse(await readFile(new URL('../../backend/src/main/resources/market-squads.json', import.meta.url)))
  const names = Object.keys(totals).map(id => marketClub({ id, name: '' }).name)
  assert.equal(new Set(names).size, 76)
  assert.ok(names.every(Boolean))
  assert.equal(marketClub({ id: 'market-541', name: 'Real Madrid CF' }).name, '皇家马德里')
  assert.equal(marketClub({ id: 'other', name: '自定义球队' }).name, '自定义球队')
})
