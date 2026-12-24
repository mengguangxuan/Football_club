import type { TransferBudget } from '../TransferBudget'
import type { TransferPayment } from '../TransferPayment'

export interface ClubFinances {
  seasonStartYear: number
  budgets: TransferBudget[]
  payments: TransferPayment[]
  salePercent: number
  unpricedFeeEur: number
}
