import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { CoachAppointment } from '@/objects/squad/coach/CoachAppointment'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { RequestStatus } from './RequestStatus'

export interface PlayerRequest {
  id: string
  coach: CoachAppointment
  athleteId: AthleteId
  openedAt: string
  statement: string
  missed: MatchId[]
  status: RequestStatus
  reply: string | null
  checked: MatchId[]
  bestMs: number
  scoreChange: number
}
