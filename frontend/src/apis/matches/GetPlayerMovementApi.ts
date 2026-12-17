import { ApiMessage } from '../ApiMessage'
import type { PlayerTracking } from './objects/matchPlayerAnalysis'

type Request = { worldId: string; matchId: string; athleteId?: string }

export class GetPlayerMovementApi extends ApiMessage<Request, PlayerTracking[]> {
  constructor(payload: Request) {
    super('GetPlayerMovementMessage', payload)
  }
}
