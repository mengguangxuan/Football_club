import type { Conversation, Relationship } from '../../dressingroom/objects/dressingRoom'
import type { Fixture, Tactic } from '../../matches/objects/match'
import type { Appointment, Athlete, Coach, Membership, Team } from '../../squad/objects/squad'
import type { Training } from '../../training/objects/training'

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
