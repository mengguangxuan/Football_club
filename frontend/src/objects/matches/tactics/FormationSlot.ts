import type { PitchPoint } from '@/objects/matches/matchplay/field/PitchPoint'
import type { Position } from '@/objects/athlete/athlete/Position'

export interface FormationSlot {
  id: string
  position: Position
  point: PitchPoint
}
