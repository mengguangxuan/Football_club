import type { CoachControl } from '@/objects/squad/coach/CoachControl'
import type { CoachId } from '@/objects/squad/coach/CoachId'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface CoachAppointment {
  coachId: CoachId
  teamId: TeamId
  startsAt: string
  endsAt: string | null
  control: CoachControl
}
