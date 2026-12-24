import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { TacticId } from '@/objects/tactics/TacticId'

export interface MatchSelection {
  tacticId: TacticId
  tacticVersion: number
  lineup: Lineup
}
