package services.dressingroom.objects

import services.matches.objects.{MatchClock, MatchId}
import services.athlete.objects.AthleteId
import services.squad.objects.{CoachId, TeamId}
import services.training.objects.TrainingId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum AthleteActionKind:
  case LeaveTrainingEarly(trainingId: TrainingId)
  case RaisePlayingTimeConcern(coachId: CoachId, matches: Vector[MatchId])
  case AvoidPassingTo(matchId: MatchId, clock: MatchClock, teammate: AthleteId, chosenInstead: AthleteId)

  case MissTraining(trainingId: TrainingId)
  case RefuseTrainingDrill(trainingId: TrainingId)
  case RefuseSubstituteAppearance(matchId: MatchId, clock: MatchClock)
  case ConfrontTeammate(teammate: AthleteId, trainingId: TrainingId)
  case RequestMeeting(coachId: CoachId)
  case AppealToBoard(teamId: TeamId, statement: String)
  case RequestTransfer(teamId: TeamId)
  case ApologizePrivately(to: RelationshipPerson, text: String)
  case MediateDispute(first: RelationshipPerson, second: RelationshipPerson)
  case SpeakPublicly(statement: PublicStatement)

object AthleteActionKind:
  given Encoder[AthleteActionKind] = deriveEncoder
  given Decoder[AthleteActionKind] = deriveDecoder
