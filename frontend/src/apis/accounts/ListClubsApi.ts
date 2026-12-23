import { ApiMessage } from '@/system/api/ApiMessage'
import type { ClubOption } from '@/objects/accounts/apiTypes/ClubOption'

export class ListClubsApi extends ApiMessage<Record<string, never>, ClubOption[]> {
  constructor(payload: Record<string, never> = {}) {
    super('ListClubsMessage', payload)
  }
}
