import { ApiMessage } from '@/system/api/ApiMessage'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { SeasonId } from '@/objects/competition/SeasonId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  matchId: MatchId
  seasonId: SeasonId
  home: TeamId
  away: TeamId
  kickoff: string
}

export class ScheduleMatchApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('ScheduleMatchMessage', payload)
  }
}
