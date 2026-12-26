import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Position } from '@/objects/athlete/athlete/Position'
import type { Tactic } from '@/objects/tactics/Tactic'
import type { ShirtNumber } from '@/objects/squad/team/ShirtNumber'

export type SquadPlayer = Athlete & { shirt?: ShirtNumber }

export function numberedRoster(players: Athlete[], shirts: ShirtNumber[]): SquadPlayer[] {
  const byId = new Map(shirts.map((s) => [s.athleteId, s]))
  return players.map((player) => ({ ...player, shirt: byId.get(player.id) }))
}

export function shirtName(roster: SquadPlayer[], id: string) {
  const player = roster.find((p) => p.id === id)
  if (!player) return id
  return (player.shirt ? player.shirt.number + ' · ' : '') + player.profile.name
}

export const playerName = (athletes: Athlete[], id: string) =>
  athletes.find((player) => player.id === id)?.profile.name ?? id

export const positionLabels: Record<Position, string> = {
  Goalkeeper: '门将',
  FullBack: '边后卫',
  CentreBack: '中后卫',
  DefensiveMidfield: '后腰',
  CentralMidfield: '中前卫',
  AttackingMidfield: '前腰',
  Winger: '边锋',
  Striker: '中锋',
}

export function defaultLineup(tactic: Tactic, roster: Athlete[], available: string[]): Lineup {
  const remaining = roster.filter((player) => available.includes(player.id))
  const starters: Lineup['starters'] = []
  for (const slot of tactic.formation.slots) {
    const player =
      remaining.find((a) => a.profile.positions.some((p) => p.position === slot.position)) ?? remaining[0]
    if (!player) break
    starters.push({ slotId: slot.id, athleteId: player.id })
    remaining.splice(remaining.indexOf(player), 1)
  }
  return { starters, substitutes: remaining.slice(0, 12).map((player) => player.id) }
}
