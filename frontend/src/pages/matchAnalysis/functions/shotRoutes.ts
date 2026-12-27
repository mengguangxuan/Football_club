import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { project } from './pitch'
import { group, numberOf, rows, type Review } from './readReport'

export function shotRoutes(review: Review, detail: DetailedMatch, side: number) {
  const { report, goals } = review
  const shots = rows(review.sides[side].movement.shotAttempts)
  return shots.map((shot, index) => {
    const start = project(group(shot.start), side)
    const ms = numberOf(group(shot.start).matchMs)
    const next = numberOf(group(shots[index + 1]?.start).matchMs) ?? Infinity
    const scored = shot.result === 'Goal'
    // Own goals and uncredited goals may have a crossing but no matching attempt.
    const goal = scored && ms !== undefined && typeof shot.shooter === 'number'
      ? goals.find(g => g.side === side && g.ms >= ms && g.ms < next &&
          detail.events.some(({ clock, fact }) => {
            if (clock.matchTimeMs !== g.ms || !('Goal' in fact) || fact.Goal.teamId !== report.teamIds[side])
              return false
            const credit = fact.Goal.credit
            return credit && 'ScoredBy' in credit && credit.ScoredBy.athleteId === report.squads[side][Number(shot.shooter)]
          }))
      : undefined
    // Offset is already relative to the shooter. Positive is down when attacking right.
    const end = goal ? { x: 100, y: 50 + 100 * goal.offset / 72 } : undefined
    return { shot, index, start, ms, scored, end }
  })
}
