import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { LineupStatus } from '@/objects/matches/matchplay/lineup/LineupStatus'

export interface PlayerState {
  athleteId: AthleteId
  status: LineupStatus
  enteredMs: number | null
  leftMs: number | null
  fitness: number
  cards: number
}
