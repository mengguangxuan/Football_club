import type { Relationship } from './dressingRoom'
import type { Fixture, Tactic } from './match'
import type { Appointment, Athlete, Coach, Conversation, Membership, Team } from './squad'

export type TrainingContent =
  | { Foundation: { exercise: 'Recovery' | 'Conditioning' | 'Technique' } }
  | { Tactical: { exercise: 'BuildUp' | 'Overlap' | 'CoverTransition'; tacticId: string; version: number; slots: string[] } }
export type TrainingState =
  | { Scheduled: Record<string, never> }
  | { Completed: { effects: { athleteId: string; fitnessBefore: number; fitnessAfter: number; leftEarly?: boolean | null }[] } }
export interface Training {
  id: string; teamId: string; coach: Appointment; startsAt: string; endsAt: string
  content: TrainingContent; participants: string[]; state: TrainingState
}

export interface Season {
  id: string; name: string; startsAt: string; endsAt: string; teams: string[]
  points: { win: number; draw: number; loss: number }
}
export interface Standing {
  teamId: string; played: number; won: number; drawn: number; lost: number
  goalsFor: number; goalsAgainst: number; points: number
}
export interface CareerSetup {
  at: string; seed: number; athletes: Athlete[]; teams: Team[]; coaches: Coach[]
  squads: Membership[]; appointments: Appointment[]
}
export interface CareerState extends CareerSetup {
  seasons: Season[]; tactics: Tactic[]; matches: Fixture[]
  training: Training[]; conversations: Conversation[]; relationships: Relationship[]
}
export interface CareerSnapshot { revision: number; state: CareerState }
export interface CareerWrite { worldId: string; expectedRevision: number; operationId: string }
export interface CareerUpdate { worldId: string; revision: number }
