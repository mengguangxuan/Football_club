import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import type { TeamId } from '@/objects/squad/team/TeamId'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
}

export class GetTeamTacticsApi extends ApiMessage<Request, Tactic[]> {
  constructor(payload: Request) {
    super('GetTeamTacticsMessage', payload)
  }
}
