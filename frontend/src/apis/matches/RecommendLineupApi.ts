import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { TacticId } from '@/objects/tactics/TacticId'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { LineupAssignment } from '@/objects/matches/matchplay/lineup/LineupAssignment'
import type { LineupRecommendation } from '@/objects/matches/apiTypes/LineupRecommendation'

interface Request {
  worldId: CareerId
  revision?: number
  matchId: MatchId
  teamId: TeamId
  tacticId: TacticId
  tacticVersion: number
  locked: LineupAssignment[]
  coverVacancies?: boolean
}

export class RecommendLineupApi extends ApiMessage<Request, LineupRecommendation> {
  constructor(payload: Request) {
    super('RecommendLineupMessage', payload)
  }
}
