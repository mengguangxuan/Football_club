import type { FormationPoint } from '@/objects/tactics/FormationPoint'
import type { Position } from '@/objects/athlete/athlete/Position'

export interface FormationSlot {
  id: string
  position: Position
  point: FormationPoint
}
