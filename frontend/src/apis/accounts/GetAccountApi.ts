import { ApiMessage } from '../ApiMessage'
import type { Account } from './objects/account'

export class GetAccountApi extends ApiMessage<Record<string, never>, Account> {
  constructor(payload: Record<string, never> = {}) {
    super('GetAccountMessage', payload)
  }
}
