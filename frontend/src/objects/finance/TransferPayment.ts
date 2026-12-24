import type { TeamId } from '@/objects/squad/team/TeamId'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'

export interface TransferPayment {
  revision: number
  instant: string
  athleteId: AthleteId
  seller: TeamId
  buyer: TeamId
  feeEur: number
  creditedEur: number
}
