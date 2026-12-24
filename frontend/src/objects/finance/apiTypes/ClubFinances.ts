import type { ClubDecision } from '../ClubDecision'
import type { TransferBudget } from '../TransferBudget'
import type { TransferPayment } from '../TransferPayment'

export interface ClubFinances {
  seasonStartYear: number
  budgets: TransferBudget[]
  payments: TransferPayment[]
  decisions: ClubDecision[]
  salePercent: number
  unpricedFeeEur: number
}
