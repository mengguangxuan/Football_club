import { ApiMessage } from '../ApiMessage'
import type { AccountSession } from './objects/account'

export class RegisterApi extends ApiMessage<{ username: string; password: string }, AccountSession> {
  constructor(payload: { username: string; password: string }) {
    super('RegisterMessage', payload)
  }
}
