import type { RequestStatus } from '@/objects/dressingroom/request/RequestStatus'
import type { AthleteAction } from '@/objects/dressingroom/athleteAction/AthleteAction'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { CoachId } from '@/objects/squad/coach/CoachId'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { SeasonId } from '@/objects/competition/SeasonId'
import type { TacticId } from '@/objects/tactics/TacticId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { TrainingId } from '@/objects/training/training/TrainingId'

export type CareerEvent =
  | { Created: Record<string, never> }
  | { MarketExpanded: Record<string, never> }
  | { SeasonAdded: { seasonId: SeasonId } }
  | { TacticSaved: { tacticId: TacticId; version: number } }
  | { MatchScheduled: { matchId: MatchId } }
  | { MatchStarted: { matchId: MatchId } }
  | { MatchChanged: { matchId: MatchId } }
  | { MatchFinished: { matchId: MatchId } }
  | { TrainingScheduled: { trainingId: TrainingId } }
  | { TrainingCompleted: { trainingId: TrainingId } }
  | { CalendarAdvanced: Record<string, never> }
  | { BudgetDecided: { teamId: TeamId } }
  | { TransferDiscussed: { teamId: TeamId; athleteId: AthleteId } }
  | { AthleteTransferred: { athleteId: AthleteId; teamId: TeamId } }
  | { CoachAppointed: { teamId: TeamId; coachId: CoachId } }
  | { RelationshipsChanged: { teamId: TeamId } }
  | { AthleteActed: { action: AthleteAction } }
  | { TeamMeetingHeld: { teamId: TeamId; meetingId: number } }
  | { PlayerRequestChanged: { teamId: TeamId; athleteId: AthleteId; requestId: string; status: RequestStatus; scoreChange: number } }
  | { ConversationRecorded: { teamId: TeamId; athleteId: AthleteId } }
