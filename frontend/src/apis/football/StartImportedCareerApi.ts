import { ApiMessage } from '../ApiMessage'
import type { Tactic } from './objects/match'

type Request = { tactics: Tactic[] }

export class StartImportedCareerApi extends ApiMessage<Request, boolean> {
  constructor(payload: Request) {
    super('StartImportedCareerMessage', payload)
  }
}
