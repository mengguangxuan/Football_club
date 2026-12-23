import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { Player } from '@/objects/matches/apiTypes/Player'
import type { TeamId } from '@/objects/squad/team/TeamId'

interface Request {
  worldId: CareerId
  revision?: number
  matchId: MatchId
  teamId: TeamId
}

export class GetMatchPlayersApi extends ApiMessage<Request, Player[]> {
  constructor(payload: Request) {
    super('GetMatchPlayersMessage', payload)
  }
}
