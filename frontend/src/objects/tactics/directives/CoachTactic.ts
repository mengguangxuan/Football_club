import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { Position } from '@/objects/athlete/athlete/Position'

type Target =
  | { Everyone: Record<string, never> }
  | { Players: { ids: AthleteId[] } }
  | { FormationPositions: { ids: string[] } }
  | { Positions: { kinds: Position[] } }

type Phase = 'Transition' | 'Settled' | null
type RunKind = 'Overlap' | 'DropDeep' | 'RunInBehind'
type OffBall = { phase: Phase; self: { side: 'Strong' | 'Weak' | null; within: number | null } }
type Instruction =
  | { WithBall: { action: 'Cross' | 'SwitchPlay' | 'Dribble' | 'ThroughBall'; phase: Phase } }
  | { Support: {
      action: { Run: { kind: RunKind } } | { StayWide: Record<string, never> }
      when: OffBall & { carrier: { who: Target; minimums: [string, number][] } | null }
    } }
  | { Defend: { action: 'Press'; when: OffBall } }

export interface CoachTactic {
  id: string
  name: string
  instruction: string
  rules: {
    target: Target
    instruction: Instruction
    tendency: 'Often' | 'Balanced' | 'Rarely'
    score: 'Leading' | 'Level' | 'Trailing' | null
  }[]
  runLimits: { group: Target; kind: RunKind; maximum: number }[]
}
