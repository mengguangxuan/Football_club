import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { CardColor } from '@/objects/matches/matchplay/officiating/CardColor'

export interface CardShown {
  athleteId: AthleteId
  color: CardColor
}
