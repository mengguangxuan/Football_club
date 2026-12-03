import { ApiMessage } from '../ApiMessage'
import type { CareerUpdate, CareerWrite } from './objects/career'
import type { MatchSelection } from './objects/match'

type Request = { write: CareerWrite; matchId: string; home: MatchSelection; away: MatchSelection }

export class StartMatchApi extends ApiMessage<Request, CareerUpdate> {
  constructor(payload: Request) {
    super('StartMatchMessage', payload)
  }
}
