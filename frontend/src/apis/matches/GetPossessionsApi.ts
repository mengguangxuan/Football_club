import { ApiMessage } from '../ApiMessage'
import type { TeamPossession } from './objects/matchRelations'

type Request = { worldId: string; matchId: string; teamId?: string }

export class GetPossessionsApi extends ApiMessage<Request, TeamPossession[]> {
  constructor(payload: Request) {
    super('GetPossessionsMessage', payload)
  }
}
