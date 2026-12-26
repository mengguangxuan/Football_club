package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.FormationPoint

final case class RehearsalSpot(point: FormationPoint, velocity: Option[RehearsalVelocity] = None)

object RehearsalSpot:
  given Encoder[RehearsalSpot] = deriveEncoder
  given Decoder[RehearsalSpot] = deriveDecoder
