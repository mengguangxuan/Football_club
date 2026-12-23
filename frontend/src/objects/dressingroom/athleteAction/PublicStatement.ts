import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { PublicStatementChannel } from '@/objects/dressingroom/athleteAction/PublicStatementChannel'
import type { PublicStatementStance } from '@/objects/dressingroom/athleteAction/PublicStatementStance'
import type { RelationshipPerson } from '@/objects/dressingroom/relationship/RelationshipPerson'

export interface PublicStatement {
  channel: PublicStatementChannel
  stance: PublicStatementStance
  text: string
  about: RelationshipPerson | null
  matchId: MatchId | null
}
