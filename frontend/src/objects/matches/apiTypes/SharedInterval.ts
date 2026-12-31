import type { MatchId } from '@/objects/matches/matchplay/MatchId'

export interface SharedInterval {
  matchId: MatchId
  enteredMs: number
  leftMs: number
}
