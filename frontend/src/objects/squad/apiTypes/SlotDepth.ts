import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { Position } from '@/objects/athlete/athlete/Position'

export interface SlotDepth {
  slotId: string
  position: Position
  candidates: AthleteId[]
  assigned: AthleteId | null
}
