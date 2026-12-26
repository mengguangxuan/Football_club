import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Tactic } from '@/objects/tactics/Tactic'
import type { PitchMarker } from './Pitch'
import type { SquadPlayer } from '../career/players'

export function formationMarkers(tactic: Tactic, lineup: Lineup, roster: SquadPlayer[]): PitchMarker[] {
  // A single-team preview can use the whole diagram for a half-pitch formation.
  const half = tactic.formation.slots.every((s) => s.point.x <= 50)
  return lineup.starters.flatMap((entry) => {
    const slot = tactic.formation.slots.find((value) => value.id === entry.slotId)
    if (!slot) return []
    const player = roster.find((p) => p.id === entry.athleteId)
    return [
      {
        id: entry.athleteId,
        label: player?.profile.name ?? entry.athleteId,
        number: player?.shirt?.number,
        point: half ? { ...slot.point, x: 5 + slot.point.x * 1.8 } : slot.point,
        side: 'home' as const,
      },
    ]
  })
}
