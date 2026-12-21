package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.TeamId

final case class Goal(teamId: TeamId, credit: Option[GoalCredit])
object Goal:
  given Encoder[Goal] = deriveEncoder
  given Decoder[Goal] = deriveDecoder
