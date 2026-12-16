import type { PitchPoint, MatchClock } from './match'

export interface PlayerPassing {
  attempts: number
  completed: number
  opponentControl: number
  outOfPlay: number
  returnedToPasser: number
  unresolved: number
  connections: { receiver: string; count: number }[]
}

export interface MatchPlayerAnalysis {
  athleteId: string
  teamId: string
  playedSeconds: number
  recordedGoals: number
  recordedShots: number | null
  keyPasses: number | null
  assists: number | null
  passing: PlayerPassing | null
  recoveries: number | null
  passLosses: number | null
  interceptions: number | null
  field: FieldStats | null
  movement: PlayerMovement | null
  keeperDistribution: { attempts: number; completed: number; shotSequences: number | null } | null
  finalFitness: number | null
  heatmap: number[][]
}

export interface TeamPossessionStats {
  teamId: string
  periods: number
  steps: number
  turnovers: number
}

export interface MatchReport {
  players: MatchPlayerAnalysis[]
  possession: TeamPossessionStats[]
  teams: TeamAnalysis[]
}

export interface ZonePassing { attempts: number; resolved: number; completed: number }
export interface PassProgress {
  defensive: ZonePassing; middle: ZonePassing; attacking: ZonePassing; closeOpponent: ZonePassing
  located: number; forward: number; progressive: number; wideIntoBox: number; centralIntoBox: number
}
export interface FieldStats {
  touches: number; fouls: number; foulsWon: number; yellows: number; reds: number
  boxShots: number; locatedShots: number; passing: PassProgress | null
  finalThirdLeft: number; finalThirdCentre: number; finalThirdRight: number
}
export interface PlayerMovement {
  average: PitchPoint; samples: number; progressiveCarries: number | null
  running: null | {
    metres: number; highIntensityRuns: number; sprintsFirstHalf: number; sprintsSecondHalf: number
    accelerations: number; decelerations: number
  }
}
export interface TurnoverImpact {
  turnover: {
    before: { lastController: string }
    after: { firstController: string; startStep: number }
    lostPass: { clock: MatchClock } | null
  }
  afterCarry: boolean | null
  at: PitchPoint | null
  shots: { clock: MatchClock; engineStep: number }[]
  goal: { clock: MatchClock } | null
}
export interface TeamAnalysis {
  teamId: string; halfTimeGoals: number | null; field: FieldStats | null
  cornerSetups: number | null; defensiveLine: number | null
  highPress: { opponentPasses: number; interceptions: number; fouls: number } | null
  recoveries: PitchPoint[] | null; losses: TurnoverImpact[] | null
}
