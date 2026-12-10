import { ApiMessage } from '../ApiMessage'
import type { CareerUpdate, CareerWrite } from '../career/objects/career'
import type { Tactic } from './objects/match'

type Request = { write: CareerWrite; tactic: Tactic }

export class SaveTacticApi extends ApiMessage<Request, CareerUpdate> {
  constructor(payload: Request) {
    super('SaveTacticMessage', payload)
  }
}
