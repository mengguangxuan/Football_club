import type { Athlete, Appointment, Position } from '../../squad/objects/squad'

export interface PitchPoint { x: number; y: number }
export interface FormationSlot {
  id: string; position: Position; inPossession: PitchPoint; outOfPossession: PitchPoint
}
export type InPossessionRole = 'HoldPosition' | 'OfferSupport' | 'Overlap' | 'RunBehind'
export type OutOfPossessionRole = 'MaintainShape' | 'Press' | 'Cover'
export interface Tactic {
  id: string
  version: number
  formation: { slots: FormationSlot[] }
  instructions: {
    inPossession: { passing: 'Short' | 'Mixed' | 'Direct'; focus: 'Balanced' | 'Left' | 'Centre' | 'Right' | 'Flanks' }
    outOfPossession: { block: 'High' | 'Mid' | 'Low'; pressing: 'OnReception' | 'WideReception' | 'HoldShape' }
    transition: { onRegain: 'Counter' | 'Retain'; onLoss: 'CounterPress' | 'Regroup' }
    mentality?: 'Cautious' | 'Balanced' | 'Attacking' | null
    width?: 'Narrow' | 'Standard' | 'Wide' | null
    adaptToScore?: boolean | null
  }
  positions: { slotId: string; inPossession: InPossessionRole; outOfPossession: OutOfPossessionRole }[]
}
export interface Lineup {
  starters: { slotId: string; athleteId: string }[]
  substitutes: string[]
}
export interface MatchSelection { tacticId: string; tacticVersion: number; lineup: Lineup }
export interface MatchClock { minute: number; sequence: number; second?: number | null }
export interface MatchPlan {
  teamId: string; coach: Appointment | null; effectiveAt: MatchClock; tactic: Tactic; lineup: Lineup
}
export interface Score { homeGoals: number; awayGoals: number }
export interface MatchFrame {
  clock: MatchClock; homePlan: number; awayPlan: number; ball: PitchPoint
  players: { athleteId: string; point: PitchPoint }[]
}
export type MatchAction =
  | { PlanApplied: { teamId: string; planIndex: number } }
  | { Substitution: { teamId: string; outgoing: string[]; incoming: string[] } }
  | { Recovery: { teamId: string; athleteId: string } }
  | { Pressure: { teamId: string; presser: string; target: string } }
  | { Progression: { teamId: string; passer: string; receiver: string } }
  | { Shot: { teamId: string; athleteId: string } }
  | { Pass: { teamId: string; passer: string; target: PitchPoint } }
  | { Stop: { teamId: string; athleteId: string } }
  | { Carry: { teamId: string; athleteId: string; direction: { dx: number; dy: number } } }
  | { Shoot: { teamId: string; athleteId: string; target: PitchPoint & { z: number } } }
  | { Kickoff: { teamId: string } }
  | { HalfTime: Record<string, never> }
  | { Goal: { teamId: string; athleteId: string } }
  | { TeamGoal: { teamId: string } }
  | { FullTime: Record<string, never> }

export interface MatchDetails {
  clock: MatchClock; score: Score; plans: MatchPlan[]; participants: Athlete[]
  appearances: string[]; substitutionsHome: number; substitutionsAway: number
  events: { clock: MatchClock; action: MatchAction }[]; frames: MatchFrame[]
  simulation?: 'Grf' | null
}
export type MatchState =
  | { Scheduled: Record<string, never> }
  | { Playing: { detail: MatchDetails } }
  | { Finished: { result: Score; detail: MatchDetails | null } }
export interface Fixture {
  id: string; seasonId: string; home: string; away: string; kickoff: string; state: MatchState
}
