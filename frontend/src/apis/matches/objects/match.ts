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
export interface PitchDirection { dx: number; dy: number }
export interface BallMotion {
  position: PitchPoint; height: number | null
  displacement: PitchDirection | null; verticalDisplacement: number | null
}
export type RestartKind = 'Kickoff' | 'GoalKick' | 'FreeKick' | 'Corner' | 'ThrowIn' | 'Penalty'
export type PlayPhase =
  | { OpenPlay: Record<string, never> }
  | { Stopped: Record<string, never> }
  | { Preparing: { kind: RestartKind } }
export interface MatchFrame {
  clock: MatchClock; homePlan: number; awayPlan: number; ball: BallMotion
  players: { athleteId: string; point: PitchPoint }[]
  motion: { athleteId: string; displacement: PitchDirection }[] | null
  control: { controller: string | null } | null
  phase: PlayPhase | null; engineStep: number | null
  intermediate?: { control: { controller: string | null }; phase: PlayPhase }[] | null
}
export interface Timed<A> { clock: MatchClock; fact: A; engineStep: number | null }
export interface Touch {
  by: string; at: PitchPoint | null
  kind: 'IntentionalKick' | 'IntentionalNonKick' | 'Accidental' | 'Unknown' | 'Unverified'
}
export interface Pass { touch: Touch; intendedReceiver: string | null; target: PitchPoint | null }
export interface Shot { touch: Touch; target: (PitchPoint & { z: number }) | null }
export type GoalCredit = { ScoredBy: { athleteId: string } } | { OwnGoalBy: { athleteId: string } }
export type TimelineFact =
  | { PlanApplied: { teamId: string; planIndex: number } }
  | { Substitution: { teamId: string; outgoing: string[]; incoming: string[] } }
  | { Recovery: { teamId: string; athleteId: string } }
  | { Pressure: { teamId: string; presser: string; target: string } }
  | { Progression: { teamId: string; passer: string; receiver: string } }
  | { Shot: Shot }
  | { Pass: Pass }
  | { Touch: Touch }
  | { Clearance: { touch: Touch } }
  | { Foul: { teamId: string; offender: string | null; victim: string | null; at: PitchPoint | null } }
  | { AdvantagePlayed: { teamId: string } }
  | { CardShown: { athleteId: string; color: 'Yellow' | 'Red' } }
  | { RestartTaken: { kind: RestartKind; teamId: string; taker: string | null; at: PitchPoint | null } }
  | { Stop: { teamId: string; athleteId: string } }
  | { Carry: { teamId: string; athleteId: string; direction: PitchDirection } }
  | { Kickoff: { teamId: string } }
  | { HalfTime: Record<string, never> }
  | { Goal: { teamId: string; credit: GoalCredit | null } }
  | { FullTime: Record<string, never> }

export interface MatchDetails {
  clock: MatchClock; score: Score; plans: MatchPlan[]; participants: Athlete[]
  appearances: string[]; substitutionsHome: number; substitutionsAway: number
  events: Timed<TimelineFact>[]; frames: MatchFrame[]
  simulation?: 'Grf' | null
  shotTrackingComplete?: boolean | null
  contactTrackingComplete?: boolean | null
}
export type MatchState =
  | { Scheduled: Record<string, never> }
  | { Playing: { detail: MatchDetails } }
  | { Finished: { result: Score; detail: MatchDetails | null } }
export interface Fixture {
  id: string; seasonId: string; home: string; away: string; kickoff: string; state: MatchState
}
