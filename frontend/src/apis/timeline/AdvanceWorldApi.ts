import { ApiMessage } from '@/system/api/ApiMessage'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  target: string
}

export class AdvanceWorldApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('AdvanceWorldMessage', payload)
  }
}
