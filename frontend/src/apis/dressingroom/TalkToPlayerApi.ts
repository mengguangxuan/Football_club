import { ApiMessage } from '../ApiMessage'
import type { CareerUpdate, CareerWrite } from '../career/objects/career'

type Request = { write: CareerWrite; teamId: string; athleteId: string; message: string }

export class TalkToPlayerApi extends ApiMessage<Request, CareerUpdate> {
  constructor(payload: Request) {
    super('TalkToPlayerMessage', payload)
  }
}
