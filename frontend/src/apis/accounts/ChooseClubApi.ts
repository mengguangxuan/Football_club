import { ApiMessage } from '@/system/api/ApiMessage'
import type { Account } from '@/objects/accounts/Account'

export class ChooseClubApi extends ApiMessage<{ clubId: string }, Account> {
  constructor(payload: { clubId: string }) {
    super('ChooseClubMessage', payload)
  }
}
