import type { PositionSuitability } from '@/objects/athlete/apiTypes/PositionSuitability'
import type { Lineup } from '../matchplay/lineup/Lineup'

export interface LineupRecommendation {
  lineup: Lineup
  starterFits: PositionSuitability[]
  vacancies: string[]
}
