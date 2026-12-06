import { ApiMessage } from '../ApiMessage'
import type { AthleteAction } from './objects/dressingRoom'

type Request = { worldId: string; teamId: string }

export class GetAthleteActionsApi extends ApiMessage<Request, AthleteAction[]> {
  constructor(payload: Request) {
    super('GetAthleteActionsMessage', payload)
  }
}
