import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { LineupAssignment } from '@/objects/matches/matchplay/lineup/LineupAssignment'

export interface Lineup {
  starters: LineupAssignment[]
  substitutes: AthleteId[]
}
