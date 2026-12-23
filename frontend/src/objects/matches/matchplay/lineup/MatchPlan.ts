import type { CoachAppointment } from '@/objects/squad/coach/CoachAppointment'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface MatchPlan {
  teamId: TeamId
  coach: CoachAppointment | null
  tactic: Tactic
  lineup: Lineup
}
