import type { ClubAccounts } from './ClubAccounts'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface TransferBudget {
  teamId: TeamId
  accounts: ClubAccounts | null
  annualEur: number
  summerNetEur: number
  supportEur: number
  emergencyEur: number
  spentEur: number
  returnedEur: number
  extraEur: number
  availableEur: number
}
