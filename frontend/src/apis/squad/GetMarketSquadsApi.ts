import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { SquadMembership } from '@/objects/squad/team/SquadMembership'

interface Request {
  worldId: CareerId
  revision?: number
}

export class GetMarketSquadsApi extends ApiMessage<Request, SquadMembership[]> {
  constructor(payload: Request) {
    super('GetMarketSquadsMessage', payload)
  }
}
