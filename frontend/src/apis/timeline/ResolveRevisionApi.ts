import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { ReadAt } from '@/objects/timeline/ReadAt'

interface Request {
  worldId: CareerId
  revision?: number
  time?: string
}

export class ResolveRevisionApi extends ApiMessage<Request, ReadAt> {
  constructor(payload: Request) {
    super('ResolveRevisionMessage', payload)
  }
}
