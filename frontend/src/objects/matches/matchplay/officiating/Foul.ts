import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface Foul {
  teamId: TeamId
  offender: AthleteId
  victim: AthleteId | null
}
