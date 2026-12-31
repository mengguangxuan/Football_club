import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { RotationPlayer } from '@/objects/squad/apiTypes/RotationPlayer'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
  from: string
  until: string
}

export class GetRotationOverviewApi extends ApiMessage<Request, RotationPlayer[]> {
  constructor(payload: Request) {
    super('GetRotationOverviewMessage', payload)
  }
}
