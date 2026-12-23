import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { CoachAppointment } from '@/objects/squad/coach/CoachAppointment'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { TrainingContent } from '@/objects/training/training/TrainingContent'
import type { TrainingId } from '@/objects/training/training/TrainingId'
import type { TrainingState } from '@/objects/training/training/TrainingState'

export interface TrainingSession {
  id: TrainingId
  teamId: TeamId
  coach: CoachAppointment
  startsAt: string
  endsAt: string
  content: TrainingContent
  participants: AthleteId[]
  state: TrainingState
}
