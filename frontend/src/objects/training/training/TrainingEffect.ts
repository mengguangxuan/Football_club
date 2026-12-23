import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'

export interface TrainingEffect {
  athleteId: AthleteId
  fitnessBefore: number
  fitnessAfter: number
  leftEarly: boolean | null
}
