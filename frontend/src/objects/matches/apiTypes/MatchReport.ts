import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { MatchResult } from '@/objects/matches/matchplay/MatchResult'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface MatchReport {
  matchId: MatchId
  schemaVersion: number
  rulesVersion: number
  build: string
  revision: number
  score: MatchResult
  halfTime: MatchResult
  teamIds: TeamId[]
  squads: AthleteId[][]
  statistics: Record<string, unknown>
}
