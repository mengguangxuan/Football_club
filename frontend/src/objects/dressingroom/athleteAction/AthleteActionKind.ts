import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { CoachId } from '@/objects/squad/coach/CoachId'
import type { MatchClock } from '@/objects/matches/matchplay/timeline/MatchClock'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { PublicStatement } from '@/objects/dressingroom/athleteAction/PublicStatement'
import type { RelationshipPerson } from '@/objects/dressingroom/relationship/RelationshipPerson'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { TrainingId } from '@/objects/training/training/TrainingId'

export type AthleteActionKind =
  | { LeaveTrainingEarly: { trainingId: TrainingId } }
  | { RaisePlayingTimeConcern: { coachId: CoachId; matches: MatchId[] } }
  | { AvoidPassingTo: { matchId: MatchId; clock: MatchClock; teammate: AthleteId; chosenInstead: AthleteId } }
  | { MissTraining: { trainingId: TrainingId } }
  | { RefuseTrainingDrill: { trainingId: TrainingId } }
  | { RefuseSubstituteAppearance: { matchId: MatchId; clock: MatchClock } }
  | { ConfrontTeammate: { teammate: AthleteId; trainingId: TrainingId } }
  | { RequestMeeting: { coachId: CoachId } }
  | { AppealToBoard: { teamId: TeamId; statement: string } }
  | { RequestTransfer: { teamId: TeamId } }
  | { ApologizePrivately: { to: RelationshipPerson; text: string } }
  | { MediateDispute: { first: RelationshipPerson; second: RelationshipPerson } }
  | { SpeakPublicly: { statement: PublicStatement } }
