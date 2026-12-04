import { ApiMessage } from '../ApiMessage'

export class LogoutApi extends ApiMessage<Record<string, never>, boolean> {
  constructor(payload: Record<string, never> = {}) {
    super('LogoutMessage', payload)
  }
}
