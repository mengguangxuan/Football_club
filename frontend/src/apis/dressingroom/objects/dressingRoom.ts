import type { MatchClock } from '../../matches/objects/match'
import type { Appointment } from '../../squad/objects/squad'

export type RelationshipPerson = { Player: { id: string } } | { Coach: { id: string } }
export type RivalryFocus = 'Possession' | 'TacticalRole' | 'PlayingTime' | 'SetPieceDuty' | 'Leadership'

export type RelationshipKind =
  | { Rivalry: { focus: RivalryFocus[] } }
  | { Following: Record<string, never> }
  | { PlayingTimeGrievance: Record<string, never> }
  | { Trust: Record<string, never> }
  | { Distrust: Record<string, never> }
  | { Mentorship: Record<string, never> }
  | { PersonalConflict: Record<string, never> }
  | { TacticalDisagreement: Record<string, never> }
  | { DisciplinaryTension: Record<string, never> }
  | { PerceivedFavoritism: { favored: string } }

export interface Relationship {
  teamId: string
  from: RelationshipPerson
  to: RelationshipPerson
  kind: RelationshipKind
}

export type PublicStatementChannel = 'PressConference' | 'MediaInterview' | 'SocialMedia' | 'ClubStatement'
export type PublicStatementStance = 'Criticism' | 'Support' | 'Apology' | 'Explanation' | 'TransferIntent'

export interface PublicStatement {
  channel: PublicStatementChannel
  stance: PublicStatementStance
  text: string
  about?: RelationshipPerson | null
  matchId?: string | null
}

export type AthleteActionKind =
  | { LeaveTrainingEarly: { trainingId: string } }
  | { RaisePlayingTimeConcern: { coachId: string; matches: string[] } }
  | { AvoidPassingTo: { matchId: string; clock: MatchClock; teammate: string; chosenInstead: string } }
  | { MissTraining: { trainingId: string } }
  | { RefuseTrainingDrill: { trainingId: string } }
  | { RefuseSubstituteAppearance: { matchId: string; clock: MatchClock } }
  | { ConfrontTeammate: { teammate: string; trainingId: string } }
  | { RequestMeeting: { coachId: string } }
  | { AppealToBoard: { teamId: string; statement: string } }
  | { RequestTransfer: { teamId: string } }
  | { ApologizePrivately: { to: RelationshipPerson; text: string } }
  | { MediateDispute: { first: RelationshipPerson; second: RelationshipPerson } }
  | { SpeakPublicly: { statement: PublicStatement } }

export interface AthleteAction {
  athleteId: string
  teamId: string
  occurredAt: string
  kind: AthleteActionKind
  relatedTo?: RelationshipPerson | null
}

export interface Conversation {
  coach: Appointment; athleteId: string; at: string; playerStatement: string; coachReply: string
  initiatedBy?: 'Coach' | 'Player' | null
}
