import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { SquadAt } from '@/objects/squad/apiTypes/SquadAt'
import type { TeamId } from '@/objects/squad/team/TeamId'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
}

export class GetRegisteredSquadApi extends ApiMessage<Request, SquadAt> {
  constructor(payload: Request) {
    super('GetRegisteredSquadMessage', payload)
  }
}
