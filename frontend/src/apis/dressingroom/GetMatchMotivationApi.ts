import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { MatchMotivation } from '@/objects/dressingroom/apiTypes/MatchMotivation'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
  matchId?: MatchId
  candidates: AthleteId[]
}

export class GetMatchMotivationApi extends ApiMessage<Request, MatchMotivation[]> {
  constructor(payload: Request) {
    super('GetMatchMotivationMessage', payload)
  }
}
