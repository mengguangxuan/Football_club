import type { MatchClock } from './match'

export type RelationshipPerson = { Player: { id: string } } | { Coach: { id: string } }
export type RelationshipKind =
  | { Rivalry: { focus: ('Possession' | 'TacticalRole')[] } }
  | { Following: Record<string, never> }
  | { PlayingTimeGrievance: Record<string, never> }

export interface Relationship {
  teamId: string
  from: RelationshipPerson
  to: RelationshipPerson
  kind: RelationshipKind
}

export type AthleteActionKind =
  | { LeaveTrainingEarly: { trainingId: string } }
  | { RaisePlayingTimeConcern: { coachId: string; matches: string[] } }
  | { AvoidPassingTo: { matchId: string; clock: MatchClock; teammate: string; chosenInstead: string } }

export interface AthleteAction {
  athleteId: string
  teamId: string
  occurredAt: string
  kind: AthleteActionKind
  relatedTo?: RelationshipPerson | null
}
