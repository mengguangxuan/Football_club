import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { MatchState } from '@/objects/matches/matchplay/MatchState'
import type { SeasonId } from '@/objects/competition/SeasonId'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface Match {
  id: MatchId
  seasonId: SeasonId
  home: TeamId
  away: TeamId
  kickoff: string
  state: MatchState
}
