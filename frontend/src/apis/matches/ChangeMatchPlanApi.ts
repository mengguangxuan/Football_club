import { ApiMessage } from '@/system/api/ApiMessage'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { MatchSelection } from '@/objects/matches/matchplay/lineup/MatchSelection'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  matchId: MatchId
  teamId: TeamId
  selection: MatchSelection
}

export class ChangeMatchPlanApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('ChangeMatchPlanMessage', payload)
  }
}
