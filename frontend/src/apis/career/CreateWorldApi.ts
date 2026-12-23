import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { CareerSetup } from '@/objects/career/career/CareerSetup'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'

interface Request {
  worldId: CareerId
  operationId: string
  setup: CareerSetup
}

export class CreateWorldApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('CreateWorldMessage', payload)
  }
}
