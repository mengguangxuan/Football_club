import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface Substitution {
  teamId: TeamId
  outgoing: AthleteId[]
  incoming: AthleteId[]
}
