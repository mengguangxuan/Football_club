import type { Account } from '@/objects/accounts/Account'

export interface AccountSession {
  account: Account
  token: string
}
