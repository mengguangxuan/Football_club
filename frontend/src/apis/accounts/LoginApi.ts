import { ApiMessage } from '@/system/api/ApiMessage'
import type { AccountSession } from '@/objects/accounts/apiTypes/AccountSession'

export class LoginApi extends ApiMessage<{ username: string; password: string }, AccountSession> {
  constructor(payload: { username: string; password: string }) {
    super('LoginMessage', payload)
  }
}
