import type { Position } from '@/objects/athlete/athlete/Position'
import type { BallAction, Phase, Rule, RunKind, SupportAction } from '../directives/CoachTactic'
import type { TeamInstructions } from '../TeamInstructions'

export interface TacticCapabilities {
  version: number
  withBall: BallAction[]
  support: SupportAction[]
  defend: 'Press'[]
  runKinds: RunKind[]
  tendencies: Rule['tendency'][]
  scores: NonNullable<Rule['score']>[]
  attackPhases: NonNullable<Phase>[]
  defencePhases: NonNullable<Phase>[]
  sides: ('Strong' | 'Weak')[]
  attributes: string[]
  positions: Position[]
  teamDefaults: TeamInstructions
  withBallFields: string[]
  supportFields: string[]
  defendFields: string[]
  maxPlayers: number
  maxRules: number
  maxLimits: number
  minRating: number
  maxRating: number
  engineVerified: boolean
}
