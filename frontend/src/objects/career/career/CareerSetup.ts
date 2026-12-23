import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Coach } from '@/objects/squad/coach/Coach'
import type { CoachAppointment } from '@/objects/squad/coach/CoachAppointment'
import type { SquadMembership } from '@/objects/squad/team/SquadMembership'
import type { Team } from '@/objects/squad/team/Team'

export interface CareerSetup {
  at: string
  seed: number
  athletes: Athlete[]
  teams: Team[]
  coaches: Coach[]
  squads: SquadMembership[]
  appointments: CoachAppointment[]
}
