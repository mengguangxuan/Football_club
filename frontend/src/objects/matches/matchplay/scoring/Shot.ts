import type { TeamId } from '@/objects/squad/team/TeamId'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'

export interface Shot {
  teamId: TeamId
  shooter: AthleteId
}
