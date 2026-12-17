import { ApiMessage } from '../ApiMessage'
import type { PlayerDistribution } from './objects/matchPlayerAnalysis'

type Request = { worldId: string; matchId: string; athleteId?: string }

export class GetPassingNetworkApi extends ApiMessage<Request, PlayerDistribution[]> {
  constructor(payload: Request) {
    super('GetPassingNetworkMessage', payload)
  }
}
