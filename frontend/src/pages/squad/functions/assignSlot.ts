import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Tactic } from '@/objects/matches/tactics/Tactic'

export function assignSlot(lineup: Lineup, tactic: Tactic, slotId: string, athleteId: string): Lineup {
  const occupying = lineup.starters.find((entry) => entry.slotId === slotId)?.athleteId
  if (occupying === athleteId) return lineup
  const oldSlot = lineup.starters.find((s) => s.athleteId === athleteId)?.slotId
  const starters = lineup.starters.filter((entry) => entry.slotId !== slotId && entry.athleteId !== athleteId)
  if (athleteId) starters.push({ slotId, athleteId })
  if (oldSlot && occupying) starters.push({ slotId: oldSlot, athleteId: occupying })
  starters.sort(
    (a, b) =>
      tactic.formation.slots.findIndex((slot) => slot.id === a.slotId) -
      tactic.formation.slots.findIndex((slot) => slot.id === b.slotId),
  )
  const substitutes = lineup.substitutes.filter((id) => id !== athleteId)
  if (occupying && !oldSlot && !substitutes.includes(occupying) && substitutes.length < 12)
    substitutes.push(occupying)
  return { starters, substitutes }
}
