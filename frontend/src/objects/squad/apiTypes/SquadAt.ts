import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { CoachAppointment } from '@/objects/squad/coach/CoachAppointment'

export interface SquadAt {
  coach: CoachAppointment | null
  members: AthleteId[]
  available: AthleteId[]
}
