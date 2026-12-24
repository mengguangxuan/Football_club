import type { ClubFinances } from '@/objects/finance/apiTypes/ClubFinances'
import { valuation } from './valuation'

export const euros = (amount: number) => '€' + amount.toLocaleString('zh-CN')
export const feeFor = (finance: ClubFinances, player: string) =>
  valuation(player)?.eur ?? finance.unpricedFeeEur

export function quote(finance: ClubFinances, player: string, buyer: string) {
  const fee = feeFor(finance, player)
  const credit = Math.floor(fee * finance.salePercent / 100)
  const available = finance.budgets.find(b => b.teamId === buyer)?.availableEur ?? 0
  return { fee, credit, available, shortfall: Math.max(fee - available, 0) }
}
