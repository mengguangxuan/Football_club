import type { ClubFinances } from '@/objects/finance/apiTypes/ClubFinances'
import { valuation } from './valuation'

export const euros = (amount: number) => '€' + amount.toLocaleString('zh-CN')
export const feeFor = (finance: ClubFinances, player: string) =>
  valuation(player)?.eur ?? finance.unpricedFeeEur

export function quote(finance: ClubFinances, player: string, buyer: string, fee = feeFor(finance, player)) {
  const credit = Math.floor(fee * finance.salePercent / 100)
  const available = finance.budgets.find(b => b.teamId === buyer)?.availableEur ?? 0
  return { fee, credit, available, shortfall: Math.max(fee - available, 0) }
}

export function rounds(finance: ClubFinances, buyer: string, seller: string, athleteId: string) {
  const moved = finance.payments.find(p => p.athleteId === athleteId)?.revision ?? -1
  return finance.decisions.flatMap(d => 'Transfer' in d && d.Transfer.buyer === buyer &&
    d.Transfer.seller === seller && d.Transfer.athleteId === athleteId &&
    d.Transfer.revision > moved ? [d.Transfer] : [])
}

export function releasedOnSale(finance: ClubFinances, seller: string, fee: number) {
  const grant = finance.decisions.flatMap(d => 'Budget' in d && d.Budget.teamId === seller ? [d.Budget] : [])[0]
  if (!grant?.conditional) return 0
  const sold = finance.payments.filter(p => p.seller === seller && p.revision > grant.revision)
    .reduce((sum, p) => sum + p.feeEur, 0)
  return sold < grant.grantedEur && sold + fee >= grant.grantedEur ? grant.grantedEur : 0
}
