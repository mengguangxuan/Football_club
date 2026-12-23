import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { PitchPoint } from '@/objects/matches/matchplay/field/PitchPoint'

export interface PlayerPosition {
  athleteId: AthleteId
  point: PitchPoint
}
