import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { LineupStatus } from '@/objects/matches/matchplay/lineup/LineupStatus'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface Player {
  matchId: MatchId
  teamId: TeamId
  athleteId: AthleteId
  started: boolean
  playedMs: number
  status: LineupStatus
  enteredMs: number | null
  leftMs: number | null
  fitness: number | null
  cards: number | null
}
