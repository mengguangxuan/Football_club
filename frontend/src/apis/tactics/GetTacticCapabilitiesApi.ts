import { ApiMessage } from '@/system/api/ApiMessage'
import type { TacticCapabilities } from '@/objects/tactics/apiTypes/TacticCapabilities'

interface Request {
  worldId: string
  revision?: number
  teamId: string
}

export class GetTacticCapabilitiesApi extends ApiMessage<Request, TacticCapabilities> {
  constructor(payload: Request) {
    super('GetTacticCapabilitiesMessage', payload)
  }
}
