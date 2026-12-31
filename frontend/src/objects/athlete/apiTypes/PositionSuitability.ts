import type { AthleteId } from '../athlete/AthleteId'
import type { Position } from '../athlete/Position'

export interface PositionSuitability {
  athleteId: AthleteId
  position: Position
  proficiency: number | null
  attributes: [string, number][]
  score: number | null
}
