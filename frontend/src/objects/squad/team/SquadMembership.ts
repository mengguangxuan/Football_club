import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface SquadMembership {
  athleteId: AthleteId
  teamId: TeamId
  startsAt: string
  endsAt: string | null
  assignedNumber: number | null
}
