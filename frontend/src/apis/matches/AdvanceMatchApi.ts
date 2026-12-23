import { ApiMessage } from '@/system/api/ApiMessage'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  matchId: MatchId
  targetMs?: number
  stopAtRestart?: boolean
  confirmWindow?: number
  recordPlayback?: boolean
}

export class AdvanceMatchApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('AdvanceMatchMessage', payload)
  }
}
