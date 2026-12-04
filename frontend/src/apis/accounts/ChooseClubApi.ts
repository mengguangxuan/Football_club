import { ApiMessage } from '../ApiMessage'
import type { Account } from './objects/account'

export class ChooseClubApi extends ApiMessage<{ clubId: string }, Account> {
  constructor(payload: { clubId: string }) {
    super('ChooseClubMessage', payload)
  }
}
