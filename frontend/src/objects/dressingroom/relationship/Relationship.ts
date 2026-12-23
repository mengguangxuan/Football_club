import type { RelationshipKind } from '@/objects/dressingroom/relationship/RelationshipKind'
import type { RelationshipPerson } from '@/objects/dressingroom/relationship/RelationshipPerson'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface Relationship {
  teamId: TeamId
  from: RelationshipPerson
  to: RelationshipPerson
  kind: RelationshipKind
}
