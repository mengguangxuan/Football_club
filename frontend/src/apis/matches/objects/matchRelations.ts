import type { GoalCredit, Pass, Shot, Timed, Touch, PitchPoint } from './match'

type Goal = { teamId: string; credit: GoalCredit | null }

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
