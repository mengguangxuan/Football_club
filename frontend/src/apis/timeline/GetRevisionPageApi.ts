import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { RevisionPage } from '@/objects/timeline/apiTypes/RevisionPage'

interface Request {
  worldId: CareerId
  after: number
  limit: number
  throughRevision?: number
}

export class GetRevisionPageApi extends ApiMessage<Request, RevisionPage> {
  constructor(payload: Request) {
    super('GetRevisionPageMessage', payload)
  }
}
