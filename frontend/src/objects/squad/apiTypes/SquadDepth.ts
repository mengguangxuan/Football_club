import type { PositionSuitability } from '@/objects/athlete/apiTypes/PositionSuitability'
import type { SlotDepth } from './SlotDepth'

export interface SquadDepth {
  slots: SlotDepth[]
  covered: number
  vacancies: string[]
  assessments: PositionSuitability[]
}
