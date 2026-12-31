import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'

export interface MatchMotivation {
  athleteId: AthleteId
  starts: number
  missed: number
  relationship: number
  selection: number
  unanswered: number
  total: number
}
