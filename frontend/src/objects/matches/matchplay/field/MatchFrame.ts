import type { MatchClock } from '@/objects/matches/matchplay/timeline/MatchClock'
import type { PitchPoint } from '@/objects/matches/matchplay/field/PitchPoint'
import type { PlayerPosition } from '@/objects/matches/matchplay/field/PlayerPosition'

export interface MatchFrame {
  clock: MatchClock
  ball: PitchPoint
  ballHeight: number | null
  players: PlayerPosition[]
}
