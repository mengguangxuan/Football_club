import { ApiMessage } from '@/system/api/ApiMessage'
import type { AccountSession } from '@/objects/accounts/apiTypes/AccountSession'

export class RegisterApi extends ApiMessage<{ username: string; password: string }, AccountSession> {
  constructor(payload: { username: string; password: string }) {
    super('RegisterMessage', payload)
  }
}
