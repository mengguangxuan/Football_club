import { ApiMessage } from '../ApiMessage'
import type { CareerUpdate, CareerWrite, Season } from './objects/career'

type Request = { write: CareerWrite; season: Season }

export class AddSeasonApi extends ApiMessage<Request, CareerUpdate> {
  constructor(payload: Request) {
    super('AddSeasonMessage', payload)
  }
}
