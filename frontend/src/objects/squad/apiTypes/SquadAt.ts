import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { CoachAppointment } from '@/objects/squad/coach/CoachAppointment'
import type { ShirtNumber } from '@/objects/squad/team/ShirtNumber'

export interface SquadAt {
  coach: CoachAppointment | null
  members: AthleteId[]
  available: AthleteId[]
  shirtNumbers: ShirtNumber[]
}
