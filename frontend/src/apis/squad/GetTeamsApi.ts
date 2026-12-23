import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { Team } from '@/objects/squad/team/Team'

interface Request {
  worldId: CareerId
  revision?: number
}

export class GetTeamsApi extends ApiMessage<Request, Team[]> {
  constructor(payload: Request) {
    super('GetTeamsMessage', payload)
  }
}
