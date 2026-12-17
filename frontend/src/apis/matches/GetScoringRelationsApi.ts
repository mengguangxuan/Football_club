import { ApiMessage } from '../ApiMessage'
import type { ScoringRelations } from './objects/matchRelations'

type Request = { worldId: string; matchId: string }

export class GetScoringRelationsApi extends ApiMessage<Request, ScoringRelations> {
  constructor(payload: Request) {
    super('GetScoringRelationsMessage', payload)
  }
}
