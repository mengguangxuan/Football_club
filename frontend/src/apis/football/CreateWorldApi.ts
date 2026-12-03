import { ApiMessage } from '../ApiMessage'
import type { CareerSetup, CareerUpdate } from './objects/career'

type Request = { worldId: string; operationId: string; setup: CareerSetup }

export class CreateWorldApi extends ApiMessage<Request, CareerUpdate> {
  constructor(payload: Request) {
    super('CreateWorldMessage', payload)
  }
}
