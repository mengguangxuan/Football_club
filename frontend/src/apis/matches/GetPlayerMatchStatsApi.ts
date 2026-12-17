import { ApiMessage } from '../ApiMessage'
import type { MatchPlayerAnalysis } from './objects/matchPlayerAnalysis'

type Request = { worldId: string; matchId: string; athleteId?: string }

export class GetPlayerMatchStatsApi extends ApiMessage<Request, MatchPlayerAnalysis[]> {
  constructor(payload: Request) {
    super('GetPlayerMatchStatsMessage', payload)
  }
}
