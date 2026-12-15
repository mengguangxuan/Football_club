package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.TeamId

final case class PlanApplied(teamId: TeamId, planIndex: Int)
object PlanApplied:
  given Encoder[PlanApplied] = deriveEncoder
  given Decoder[PlanApplied] = deriveDecoder
