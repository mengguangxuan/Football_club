import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { Player } from '@/objects/matches/apiTypes/Player'

export interface AppearanceGame {
  matchId: MatchId
  kickoff: string
  opponent: TeamId
  members: AthleteId[]
  players: Player[] | null
}
