import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { Coach } from '@/objects/squad/coach/Coach'

interface Request {
  worldId: CareerId
  revision?: number
}

export class GetCoachesApi extends ApiMessage<Request, Coach[]> {
  constructor(payload: Request) {
    super('GetCoachesMessage', payload)
  }
}
