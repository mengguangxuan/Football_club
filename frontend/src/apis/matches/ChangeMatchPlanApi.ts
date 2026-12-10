import { ApiMessage } from '../ApiMessage'
import type { CareerUpdate, CareerWrite } from '../career/objects/career'
import type { MatchSelection } from './objects/match'

type Request = { write: CareerWrite; matchId: string; teamId: string; selection: MatchSelection }

export class ChangeMatchPlanApi extends ApiMessage<Request, CareerUpdate> {
  constructor(payload: Request) {
    super('ChangeMatchPlanMessage', payload)
  }
}
