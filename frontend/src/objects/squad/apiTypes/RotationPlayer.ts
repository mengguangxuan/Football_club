import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { AthleteCondition } from '@/objects/athlete/athlete/AthleteCondition'

export interface RotationPlayer {
  athleteId: AthleteId
  available: boolean
  condition: AthleteCondition
  starts: number
  substituteEntries: number
  unused: number
  notRegistered: number
  missing: number
  outsideSquad: number
  playedMs: number
}
