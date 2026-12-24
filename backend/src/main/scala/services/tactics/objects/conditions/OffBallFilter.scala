package services.tactics.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class OffBallFilter(
  side: Option[RelativeSide] = None, within: Option[Metres] = None)

object OffBallFilter:
  given Encoder[OffBallFilter] = deriveEncoder
  given Decoder[OffBallFilter] = deriveDecoder[OffBallFilter]
    .validate(TacticDecoding.fields("side", "within"), "Unknown OffBallFilter field")
