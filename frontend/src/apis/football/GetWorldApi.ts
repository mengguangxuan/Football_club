import { ApiMessage } from '../ApiMessage'
import type { CareerSnapshot } from './objects/career'

type Request = { worldId: string; revision?: number }

export class GetWorldApi extends ApiMessage<Request, CareerSnapshot> {
  constructor(payload: Request) {
    super('GetWorldMessage', payload)
  }
}
