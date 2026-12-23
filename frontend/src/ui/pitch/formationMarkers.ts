import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import type { PitchMarker } from './Pitch'
import { playerName } from '../career/players'

export function formationMarkers(tactic: Tactic, lineup: Lineup, roster: Athlete[]): PitchMarker[] {
  return lineup.starters.flatMap((entry) => {
    const slot = tactic.formation.slots.find((value) => value.id === entry.slotId)
    if (!slot) return []
    return [
      {
        id: entry.athleteId,
        label: playerName(roster, entry.athleteId),
        number: roster.findIndex((player) => player.id === entry.athleteId) + 1,
        point: slot.point,
        side: 'home' as const,
      },
    ]
  })
}
