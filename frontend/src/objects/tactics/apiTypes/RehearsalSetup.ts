import type { RehearsalSpot } from './RehearsalSpot'

export interface RehearsalSetup {
  players: RehearsalSpot[]
  opponents: RehearsalSpot[]
  opponentHolder: number | null
  seed: number
  useDirectives: boolean
}
