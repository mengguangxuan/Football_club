import { ApiMessage } from '../ApiMessage'
import type { ClubEntry } from './objects/account'

export class ListClubsApi extends ApiMessage<Record<string, never>, ClubEntry[]> {
  constructor(payload: Record<string, never> = {}) {
    super('ListClubsMessage', payload)
  }
}
