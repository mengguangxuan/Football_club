import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { TeamId } from '@/objects/squad/team/TeamId'

interface Request {
  worldId: CareerId
  teamId: TeamId
  from: string
  until: string
  revision?: number
}

export class GetTeamFixturesApi extends ApiMessage<Request, Match[]> {
  constructor(payload: Request) {
    super('GetTeamFixturesMessage', payload)
  }
}
