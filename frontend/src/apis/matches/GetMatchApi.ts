import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'

interface Request {
  worldId: CareerId
  matchId: MatchId
  revision?: number
}

export class GetMatchApi extends ApiMessage<Request, Match> {
  constructor(payload: Request) {
    super('GetMatchMessage', payload)
  }
}
