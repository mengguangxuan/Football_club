import { ApiMessage } from '@/system/api/ApiMessage'
import type { Account } from '@/objects/accounts/Account'

export class GetAccountApi extends ApiMessage<Record<string, never>, Account> {
  constructor(payload: Record<string, never> = {}) {
    super('GetAccountMessage', payload)
  }
}
