import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { LineupAssignment } from '@/objects/matches/matchplay/lineup/LineupAssignment'
import type { MatchPlan } from '@/objects/matches/matchplay/lineup/MatchPlan'
import type { MatchSelection } from '@/objects/matches/matchplay/lineup/MatchSelection'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
export function selection(tactic: Tactic, lineup: Lineup): MatchSelection {
  return { tacticId: tactic.id, tacticVersion: tactic.version, lineup }
}
export function valid(tactic: Tactic, lineup: Lineup, available: string[]) {
  const { starters, substitutes } = lineup
  const ids = [...starters.map((s) => s.athleteId), ...substitutes]
  return (
    starters.length === 11 &&
    substitutes.length <= 12 &&
    new Set(ids).size === ids.length &&
    ids.every((id) => available.includes(id)) &&
    tactic.formation.slots.every((s) => starters.some((p) => p.slotId === s.id))
  )
}
export function plans(detail: DetailedMatch, team: string) {
  let current = detail.openingPlans.find((p) => p.teamId === team)!
  const bench = new Set(current.lineup.substitutes)
  const used = detail.playerStates.filter((p) => bench.has(p.athleteId) && p.enteredMs != null).length
  for (const { fact } of detail.events) {
    if ('MatchPlan' in fact && fact.MatchPlan.teamId === team) current = fact.MatchPlan
  }
  const pending = detail.pending.find((p) => p.teamId === team)
  const plan = pending ?? current
  const departed = new Set(
    detail.playerStates
      .filter((p) => 'Dismissed' in p.status || 'Withdrawn' in p.status)
      .map((p) => p.athleteId),
  )
  const starters = plan.lineup.starters.filter((s) => !departed.has(s.athleteId))
  const substitutes = plan.lineup.substitutes.filter((id) => !departed.has(id))
  const reserved = starters.filter(
    (s) => !current.lineup.starters.some((c) => c.athleteId === s.athleteId),
  ).length
  return { plan, current, pending, starters, substitutes, used, reserved }
}
export function adjust(
  plan: MatchPlan,
  tactic: Tactic,
  starters: LineupAssignment[],
  substitutes: string[],
  out?: string,
  into?: string,
) {
  return selection(tactic, {
    starters: starters.map(({ slotId, athleteId }) => ({
      slotId: tactic.formation.slots[plan.tactic.formation.slots.findIndex((s) => s.id === slotId)].id,
      athleteId: athleteId === out && into ? into : athleteId,
    })),
    substitutes: substitutes.filter((id) => id !== into),
  })
}
