import { ApiMessage } from '../ApiMessage'
import type { CareerUpdate, CareerWrite } from './objects/career'

type Request = { write: CareerWrite; matchId: string }

export class ResolveMatchSummaryApi extends ApiMessage<Request, CareerUpdate> {
  constructor(payload: Request) {
    super('ResolveMatchSummaryMessage', payload)
  }
}
