import { ApiMessage } from '../ApiMessage'
import type { MatchReport } from './objects/matchPlayerAnalysis'

type Request = { worldId: string; matchId: string }

export class GetMatchReportApi extends ApiMessage<Request, MatchReport> {
  constructor(payload: Request) {
    super('GetMatchReportMessage', payload)
  }
}
