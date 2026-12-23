import type { AthleteActionKind } from '@/objects/dressingroom/athleteAction/AthleteActionKind'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { RelationshipPerson } from '@/objects/dressingroom/relationship/RelationshipPerson'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface AthleteAction {
  athleteId: AthleteId
  teamId: TeamId
  occurredAt: string
  kind: AthleteActionKind
  relatedTo: RelationshipPerson | null
}
