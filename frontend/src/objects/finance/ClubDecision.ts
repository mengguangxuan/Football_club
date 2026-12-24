import type { TeamId } from '@/objects/squad/team/TeamId'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { NegotiationStatus } from './NegotiationStatus'

interface Response {
  revision: number
  reason: string
  reply: string
  ai: boolean
}
export type ClubDecision =
  | { Budget: Response & {
      teamId: TeamId
      requestedEur: number
      grantedEur: number
      conditional: boolean
    } }
  | { Transfer: Response & {
      buyer: TeamId
      seller: TeamId
      athleteId: AthleteId
      offerEur: number | null
      status: NegotiationStatus
      priceEur: number
    } }
