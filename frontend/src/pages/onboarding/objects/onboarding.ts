import type { Account, ClubOption } from '../../../apis/accounts/objects/account'

export type AuthMode = 'login' | 'register'

export type OnboardingPhase =
  | { stage: 'loading' }
  | { stage: 'credentials' }
  | { stage: 'catalog'; account: Account }
  | { stage: 'clubs'; account: Account; clubs: ClubOption[] }
  | { stage: 'career'; account: Account; clubs: ClubOption[]; club: ClubOption }
