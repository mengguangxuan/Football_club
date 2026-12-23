import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { MatchReport } from '@/objects/matches/apiTypes/MatchReport'

interface Request {
  worldId: CareerId
  matchId: MatchId
  revision?: number
}

export class GetMatchReportApi extends ApiMessage<Request, MatchReport> {
  constructor(payload: Request) {
    super('GetMatchReportMessage', payload)
  }
}
