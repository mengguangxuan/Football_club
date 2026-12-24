import test from 'node:test'
import assert from 'node:assert/strict'
import { load } from './modules.mjs'

const { filterPlayers, peers } = await load('pages/transfers/functions/market')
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
