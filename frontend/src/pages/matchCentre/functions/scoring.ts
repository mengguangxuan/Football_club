import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import type { Impact } from '@/ui/pitch/GoalNet'
import { playerName } from '@/ui/career/players'

export function scoreAt(detail: DetailedMatch, home: string, ms: number) {
  let left = 0, right = 0
  let last: { ms: number; goal: boolean; name: string; team: string; shooter?: string } | undefined
  for (const { fact, clock } of detail.events) {
    if (clock.matchTimeMs > ms) break
    if ('Goal' in fact) {
      const { credit, teamId } = fact.Goal
      if (teamId === home) left++
      else right++
      const name = !credit ? '' : 'ScoredBy' in credit ? playerName(detail.participants, credit.ScoredBy.athleteId)
        : playerName(detail.participants, credit.OwnGoalBy.athleteId) + '（乌龙）'
      last = { ms: clock.matchTimeMs, goal: true, name, team: teamId }
    } else if ('Shot' in fact) {
      last = { ms: clock.matchTimeMs, goal: false, shooter: fact.Shot.shooter, name: playerName(detail.participants, fact.Shot.shooter),
        team: fact.Shot.teamId }
    }
  }
  return { score: left + ' : ' + right, last }
}

// Match coordinates are normalised by GRF. Use the closest recorded ball at the line when available.
export function goalImpact(frames: MatchFrame[], at: number, homeScored: boolean): Impact | undefined {
  let ball: MatchFrame['ball'] | undefined
  let best = Infinity
  for (const f of frames) {
    const delta = Math.abs(f.clock.matchTimeMs - at)
    if (delta > 1100) continue
    const { x, y } = f.ball
    const distance = Math.min(Math.abs(x), Math.abs(100 - x))
    const cost = distance * 200 + delta
    if (distance < 12 && Math.abs(y - 50) < 12 && cost < best) {
      best = cost
      ball = f.ball
    }
  }
  if (!ball && !frames.some(f => Math.abs(f.clock.matchTimeMs - at) <= 1100)) return
  const right = ball ? ball.x > 50 : homeScored
  const height = Math.max(.15, Math.min(.85, .5 + ((ball?.y ?? 50) - 50) / 11))
  return { side: right ? 'right' : 'left', at, height }
}

export function goalBetween(detail: DetailedMatch, from: number, to: number) {
  return detail.events.find(e => 'Goal' in e.fact && e.clock.matchTimeMs > from && e.clock.matchTimeMs <= to)
}
