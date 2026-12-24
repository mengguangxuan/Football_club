import { ApiMessage } from '@/system/api/ApiMessage'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  teamId: TeamId
  amountEur: number
  reason: string
}

export class RequestBudgetApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('RequestBudgetMessage', payload)
  }
}
