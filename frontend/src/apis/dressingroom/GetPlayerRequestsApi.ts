import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { PlayerRequest } from '@/objects/dressingroom/request/PlayerRequest'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
}

export class GetPlayerRequestsApi extends ApiMessage<Request, PlayerRequest[]> {
  constructor(payload: Request) {
    super('GetPlayerRequestsMessage', payload)
  }
}
