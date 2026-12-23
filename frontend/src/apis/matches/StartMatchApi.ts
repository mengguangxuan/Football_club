import { ApiMessage } from '@/system/api/ApiMessage'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { MatchSelection } from '@/objects/matches/matchplay/lineup/MatchSelection'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  matchId: MatchId
  home: MatchSelection
  away: MatchSelection
}

export class StartMatchApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('StartMatchMessage', payload)
  }
}
