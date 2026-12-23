import type { AthleteAttributes } from '@/objects/athlete/athlete/AthleteAttributes'
import type { AthleteCondition } from '@/objects/athlete/athlete/AthleteCondition'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { AthleteProfile } from '@/objects/athlete/athlete/AthleteProfile'

export interface Athlete {
  id: AthleteId
  profile: AthleteProfile
  attributes: AthleteAttributes
  condition: AthleteCondition
}
