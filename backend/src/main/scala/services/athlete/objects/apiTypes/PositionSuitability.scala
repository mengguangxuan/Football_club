package services.athlete.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.{AthleteId, Attribute, Position}

final case class PositionSuitability(
  athleteId: AthleteId,
  position: Position,
  proficiency: Option[Int],
  attributes: Vector[(Attribute, Float)],
  score: Option[Int]
)

object PositionSuitability:
  given Encoder[PositionSuitability] = deriveEncoder
  given Decoder[PositionSuitability] = deriveDecoder
