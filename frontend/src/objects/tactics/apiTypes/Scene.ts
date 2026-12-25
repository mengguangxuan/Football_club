import type { Phase, Rule } from '../directives/CoachTactic'

type Empty = Record<string, never>
export type OwnHolder = { Player: { id: string } } | { InFlight: Empty } | { Unknown: Empty }
type PossessionCase =
  | { Ours: { phase: Phase; holder: OwnHolder } }
  | { Theirs: { phase: Phase; confirmedHolder: boolean | null } }
  | { Disputed: Empty }
  | { Unknown: Empty }

export interface Scene {
  score: Rule['score']
  possession: PossessionCase
  ballLane: 'Left' | 'Centre' | 'Right' | null
  distances: { player: string; metres: number }[]
}
