import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { load } from './modules.mjs'

const { numberedRoster, shirtName } = await load('ui/career/players')
const { formationMarkers } = await load('ui/pitch/formationMarkers')
const { matchMarkers } = await load('ui/pitch/matchMarkers')
const { Roster } = await load('pages/squad/components/Roster.tsx')
const data = JSON.parse(readFileSync('../backend/src/main/resources/shirt-numbers-2026.json', 'utf8'))
const names = { 1485: 'Bruno Fernandes', 1165: 'Matheus Cunha', 19220: 'M. Mount' }
const players = Object.entries(names).map(([id, name]) => ({ id: 'api-football-' + id,
  profile: { name, positions: [] }, condition: { fitness: 95 }, attributes: {} }))
const shirts = players.map(({ id }) => ({ athleteId: id, number: data['man-utd'][id], assigned: false }))
const roster = numberedRoster(players, shirts.slice().reverse())
const lineup = { starters: roster.map(({ id }, i) => ({ slotId: 's' + i, athleteId: id })), substitutes: [] }
const tactic = { formation: { slots: lineup.starters.map(({ slotId }) => ({ id: slotId, point: { x: 10, y: 40 } })) } }

test('English squad references are unique within each team and resolve United shirt conflicts', () => {
  assert.equal(Object.keys(data).length, 20)
  for (const club of Object.values(data)) {
    const numbers = Object.values(club)
    assert.ok(numbers.length >= 11 && numbers.every((n) => Number.isInteger(n) && n >= 1 && n <= 99))
    assert.equal(numbers.length, new Set(numbers).size)
  }
  assert.equal(Object.keys(data['man-utd']).length, 33)
  assert.equal(data['man-utd']['api-football-383770'], 38)
  assert.equal(shirtName(roster, 'api-football-1485'), '8 · Bruno Fernandes')
})

test('roster order, position changes and substitutions do not renumber players', () => {
  const shuffled = roster.slice().reverse()
  const swapped = { ...lineup, starters: lineup.starters.map((s, i) => ({ ...s, slotId: 's' + (2 - i) })) }
  for (const l of [lineup, swapped]) {
    const markers = formationMarkers(tactic, l, shuffled)
    assert.deepEqual(Object.fromEntries(markers.map((m) => [m.label, m.number])),
      { 'Bruno Fernandes': 8, 'Matheus Cunha': 10, 'M. Mount': 7 })
  }
  const html = renderToStaticMarkup(createElement(Roster, { available: [], roster, lineup, change() {} }))
  assert.match(html, /号码/)
  assert.match(html, />8<[^]*Bruno Fernandes/)
  assert.doesNotMatch(html, />s[0-9]</)
  assert.ok(formationMarkers(tactic, lineup, players).every((m) => m.number === undefined))
})

test('match numbers follow the opening registration including the bench and opposing shirts', () => {
  const opening = { teamId: 'home', lineup: { starters: lineup.starters.slice(0, 2), substitutes: [players[2].id] },
    shirtNumbers: shirts }
  const away = { teamId: 'away', lineup: { starters: [{ athleteId: 'rival' }], substitutes: [] },
    shirtNumbers: [{ athleteId: 'rival', number: 8, assigned: false }] }
  const detail = { participants: [...players, { id: 'rival', profile: { name: 'Away' } }].reverse(),
    openingPlans: [away, opening] }
  const markers = matchMarkers(detail, 'home')
  assert.equal(markers.get('api-football-19220').number, 7)
  assert.equal(markers.get('api-football-1485').number, 8)
  assert.equal(markers.get('rival').number, 8)
  assert.equal(markers.get('rival').side, 'away')
  assert.equal(matchMarkers({ ...detail, openingPlans: [{ ...away, shirtNumbers: null }] }, 'home').get('rival').number, undefined)
})

test('single-team previews spread half-pitch slots without changing formation coordinates', () => {
  const slots = tactic.formation.slots.map((s, i) => ({ ...s, point: { x: [3, 29, 49][i], y: 50 } }))
  const preview = () => formationMarkers({ formation: { slots } }, lineup, roster)
  assert.ok(preview().at(-1).point.x > 90)
  assert.equal(slots[2].point.x, 49)
  slots[2].point.x = 78
  assert.deepEqual(preview().map((p) => p.point), slots.map((s) => s.point))
})
