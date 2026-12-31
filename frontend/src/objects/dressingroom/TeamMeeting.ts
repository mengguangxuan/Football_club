import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { CoachAppointment } from '@/objects/squad/coach/CoachAppointment'
import type { RequestReply } from './request/RequestReply'

export interface TeamMeeting {
  id: number
  coach: CoachAppointment
  startedAt: string
  topic: string
  opening: string
  responses: [AthleteId, string][]
  decisions: Record<string, RequestReply>
}
