import type { CoachAppointment } from '@/objects/squad/coach/CoachAppointment'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Tactic } from '@/objects/tactics/Tactic'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { ShirtNumber } from '@/objects/squad/team/ShirtNumber'

export interface MatchPlan {
  teamId: TeamId
  coach: CoachAppointment | null
  tactic: Tactic
  lineup: Lineup
  shirtNumbers: ShirtNumber[] | null
}
