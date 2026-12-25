import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { Position } from '@/objects/athlete/athlete/Position'

export type Target =
  | { Everyone: Record<string, never> }
  | { Players: { ids: AthleteId[] } }
  | { FormationPositions: { ids: string[] } }
  | { Positions: { kinds: Position[] } }

export type Phase = 'Transition' | 'Settled' | null
export type RunKind = 'Overlap' | 'DropDeep' | 'RunInBehind'
export type OffBall = { phase: Phase; self: { side: 'Strong' | 'Weak' | null; within: number | null } }
export type Instruction =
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

export type Rule = CoachTactic['rules'][number]
export type RunLimit = CoachTactic['runLimits'][number]
export type BallAction = Extract<Instruction, { WithBall: unknown }>['WithBall']['action']
export type SupportAction = Extract<Instruction, { Support: unknown }>['Support']['action']
export type Action = BallAction | RunKind | 'StayWide' | 'Press'
