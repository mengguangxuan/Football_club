import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { AthleteCondition } from '@/objects/athlete/athlete/AthleteCondition'

export interface ConditionSample {
  athleteId: AthleteId
  revision: number
  instant: string
  condition: AthleteCondition
}
