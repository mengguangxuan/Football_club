import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { PitchMarker } from './Pitch'

// Both sides may wear the same number. A substitution changes the player at a position.
export function matchMarkers(detail: DetailedMatch, home: string) {
  const byId = new Map<string, Omit<PitchMarker, 'point'>>()
  const names = new Map(detail.participants.map((p) => [p.id, p.profile.name]))
  for (const plan of detail.openingPlans) {
    const shirts = new Map(plan.shirtNumbers?.map((s) => [s.athleteId, s.number]))
    const { starters, substitutes } = plan.lineup
    for (const id of [...starters.map((s) => s.athleteId), ...substitutes]) {
      byId.set(id, { id, label: names.get(id) ?? id, number: shirts.get(id), side: plan.teamId === home ? 'home' : 'away' })
    }
  }
  return byId
}
