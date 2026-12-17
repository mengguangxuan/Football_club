import { ApiMessage } from '../ApiMessage'
import type { TurnoverImpact } from './objects/matchRelations'

type Request = { worldId: string; matchId: string; teamId?: string }

export class GetTurnoversApi extends ApiMessage<Request, TurnoverImpact[]> {
  constructor(payload: Request) {
    super('GetTurnoversMessage', payload)
  }
}
