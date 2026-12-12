import { ApiMessage } from '../ApiMessage'
import type { MatchPlayerAnalysis } from './objects/matchPlayerAnalysis'

type Request = { worldId: string; matchId: string }

export class GetMatchAnalysisApi extends ApiMessage<Request, MatchPlayerAnalysis[]> {
  constructor(payload: Request) {
    super('GetMatchAnalysisMessage', payload)
  }
}
