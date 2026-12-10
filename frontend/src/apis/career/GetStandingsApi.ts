import { ApiMessage } from '../ApiMessage'
import type { Standing } from './objects/career'

type Request = { worldId: string; seasonId: string; revision?: number }

export class GetStandingsApi extends ApiMessage<Request, Standing[]> {
  constructor(payload: Request) {
    super('GetStandingsMessage', payload)
  }
}
