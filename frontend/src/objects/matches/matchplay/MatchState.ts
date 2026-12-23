import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { MatchResult } from '@/objects/matches/matchplay/MatchResult'

export type MatchState =
  | { Scheduled: Record<string, never> }
  | { Playing: { detail: DetailedMatch } }
  | { Finished: { result: MatchResult; detail: DetailedMatch | null } }
