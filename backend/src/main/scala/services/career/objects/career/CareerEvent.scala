package services.career.objects

import services.tactics.objects.TacticId
import services.competition.objects.SeasonId
import services.dressingroom.objects.{AthleteAction, RequestStatus}
import services.matches.objects.MatchId
import services.athlete.objects.AthleteId
import services.squad.objects.{CoachId, TeamId}
import services.training.objects.TrainingId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum CareerEvent:
  case Created
  case MarketExpanded
  case SeasonAdded(seasonId: SeasonId)
  case TacticSaved(tacticId: TacticId, version: Int)
  case MatchScheduled(matchId: MatchId)
  case MatchStarted(matchId: MatchId)
  case MatchChanged(matchId: MatchId)
  case MatchFinished(matchId: MatchId)
  case TrainingScheduled(trainingId: TrainingId)
  case TrainingCompleted(trainingId: TrainingId)
  case CalendarAdvanced
  case AthleteTransferred(athleteId: AthleteId, teamId: TeamId)
  case BudgetDecided(teamId: TeamId)
  case TransferDiscussed(teamId: TeamId, athleteId: AthleteId)
  case CoachAppointed(teamId: TeamId, coachId: CoachId)
  case RelationshipsChanged(teamId: TeamId)
  case AthleteActed(action: AthleteAction)
  case TeamMeetingHeld(teamId: TeamId, meetingId: Long)
  case PlayerRequestChanged(teamId: TeamId, athleteId: AthleteId, requestId: String, status: RequestStatus, scoreChange: Int)
  case ConversationRecorded(teamId: TeamId, athleteId: AthleteId)

object CareerEvent:
  given Encoder[CareerEvent] = deriveEncoder
  given Decoder[CareerEvent] = deriveDecoder
