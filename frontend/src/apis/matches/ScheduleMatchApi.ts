import { ApiMessage } from '../ApiMessage'
import type { CareerUpdate, CareerWrite } from '../career/objects/career'

type Request = { write: CareerWrite; matchId: string; seasonId: string; home: string; away: string; kickoff: string }

export class ScheduleMatchApi extends ApiMessage<Request, CareerUpdate> {
  constructor(payload: Request) {
    super('ScheduleMatchMessage', payload)
  }
}
