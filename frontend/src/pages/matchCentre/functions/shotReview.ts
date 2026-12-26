import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { group, numberOf, rows, type Review } from '@/pages/matchAnalysis/functions/readReport'
import { label } from '@/pages/matchAnalysis/functions/labels'

// Older recordings omitted shots. The frozen report uses the same side and squad order.
export function withShots(detail: DetailedMatch, review: Review) {
  const events = [...detail.events]
  const outcomes = new Map<string, string>()
  const recorded = new Set(events.flatMap(({ fact, clock }) =>
    'Shot' in fact ? [clock.matchTimeMs + '/' + fact.Shot.shooter] : []))
  for (const [side, data] of review.sides.entries()) {
    for (const shot of rows(data.movement.shotAttempts)) {
      const ms = numberOf(group(shot.start).matchMs)
      const shooter = review.report.squads[side][Number(shot.shooter)]
      if (ms === undefined || !shooter) continue
      const key = ms + '/' + shooter
      if (!recorded.has(key)) events.push({
        clock: { matchTimeMs: ms, sequence: -events.length - 1 },
        fact: { Shot: { teamId: review.report.teamIds[side], shooter } },
      })
      if (shot.result !== 'Goal') outcomes.set(key, label(shot.result))
    }
  }
  events.sort((a, b) => a.clock.matchTimeMs - b.clock.matchTimeMs || a.clock.sequence - b.clock.sequence)
  return { detail: { ...detail, events }, outcomes }
}
