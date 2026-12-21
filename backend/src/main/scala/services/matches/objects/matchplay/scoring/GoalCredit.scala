package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

enum GoalCredit:
  case ScoredBy(athleteId: AthleteId)
  case OwnGoalBy(athleteId: AthleteId)

object GoalCredit:
  given Encoder[GoalCredit] = deriveEncoder
  given Decoder[GoalCredit] = deriveDecoder
