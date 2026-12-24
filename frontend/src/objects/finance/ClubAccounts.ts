import type { TeamId } from '@/objects/squad/team/TeamId'

export interface ClubAccounts {
  teamId: TeamId
  year: string
  source: string
  revenueGbp: number
  wagesGbp: number
  preTaxGbp: number | null
  boughtGbp: number
  soldGbp: number
}
