import { ApiMessage } from '../ApiMessage'
import type { PassOutcome } from './objects/matchRelations'

type Request = { worldId: string; matchId: string; athleteId?: string }

export class GetPassOutcomesApi extends ApiMessage<Request, PassOutcome[]> {
  constructor(payload: Request) {
    super('GetPassOutcomesMessage', payload)
  }
}
