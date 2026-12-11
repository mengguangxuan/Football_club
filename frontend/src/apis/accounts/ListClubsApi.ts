import { ApiMessage } from '../ApiMessage'
import type { ClubOption } from './objects/account'

export class ListClubsApi extends ApiMessage<Record<string, never>, ClubOption[]> {
  constructor(payload: Record<string, never> = {}) {
    super('ListClubsMessage', payload)
  }
}
