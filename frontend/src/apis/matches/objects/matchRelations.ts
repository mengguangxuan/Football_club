import type { GoalCredit, Pass, Shot, Timed, RestartKind, Touch, PitchPoint } from './match'

export type PassEnd =
  | { ReceivedBy: { teammate: string } }
  | { OpponentControl: { opponent: string } }
  | { ReturnedToPasser: Record<string, never> }
  | { OutOfPlay: { restart: RestartKind } }
  | { Interrupted: Record<string, never> }

export interface PassOutcome { pass: Timed<Pass>; end: Timed<PassEnd> | null }
type Goal = { teamId: string; credit: GoalCredit | null }
export interface ScoringRelations {
  keyPasses: { pass: Timed<Pass>; shot: Timed<Shot> }[]
  scoringShots: { shot: Timed<Shot>; goal: Timed<Goal> }[]
  assists: { pass: Timed<Pass>; goal: Timed<Goal> }[]
}

export interface TeamPossession {
  teamId: string; startStep: number; endStep: number; firstController: string; lastController: string
}

export interface TurnoverImpact {
  turnover: {
    before: TeamPossession; after: TeamPossession
    lostPass: Timed<Pass> | null; interception: Timed<Touch> | null
  }
  afterCarry: boolean | null
  at: PitchPoint | null
  shots: Timed<Shot>[]
  goal: Timed<Goal> | null
}
