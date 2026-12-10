import { ApiMessage } from '../ApiMessage'
import type { CareerUpdate, CareerWrite } from '../career/objects/career'

type Request = { write: CareerWrite; teamId: string; athleteId: string; playerStatement: string; coachReply: string }

export class RecordConversationApi extends ApiMessage<Request, CareerUpdate> {
  constructor(payload: Request) {
    super('RecordConversationMessage', payload)
  }
}
