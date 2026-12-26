import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'

export interface ShirtNumber {
  athleteId: AthleteId
  number: number
  assigned: boolean
}
