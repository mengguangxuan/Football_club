import type { MatchClock } from '@/objects/matches/matchplay/timeline/MatchClock'

export interface Timed<A> {
  clock: MatchClock
  fact: A
}
