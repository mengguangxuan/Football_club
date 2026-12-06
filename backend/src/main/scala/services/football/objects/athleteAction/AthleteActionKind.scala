package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum AthleteActionKind:
  case LeaveTrainingEarly(trainingId: TrainingId)
  case RaisePlayingTimeConcern(coachId: CoachId, matches: Vector[MatchId])
  case AvoidPassingTo(matchId: MatchId, clock: MatchClock, teammate: AthleteId, chosenInstead: AthleteId)

object AthleteActionKind:
  given Encoder[AthleteActionKind] = deriveEncoder
  given Decoder[AthleteActionKind] = deriveDecoder
