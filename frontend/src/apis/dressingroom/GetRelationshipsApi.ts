import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { Relationship } from '@/objects/dressingroom/relationship/Relationship'
import type { TeamId } from '@/objects/squad/team/TeamId'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
}

export class GetRelationshipsApi extends ApiMessage<Request, Relationship[]> {
  constructor(payload: Request) {
    super('GetRelationshipsMessage', payload)
  }
}
