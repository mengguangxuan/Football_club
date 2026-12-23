import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'

interface Request {
  worldId: CareerId
  matchId: MatchId
  afterRevision: number
  throughRevision: number
}

export class GetMatchPlaybackApi extends ApiMessage<Request, MatchFrame[]> {
  constructor(payload: Request) {
    super('GetMatchPlaybackMessage', payload)
  }
}
