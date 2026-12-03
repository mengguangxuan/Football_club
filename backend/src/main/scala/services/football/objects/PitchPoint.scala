package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PitchPoint(x: Double, y: Double)

object PitchPoint:
  given Encoder[PitchPoint] = deriveEncoder
  given Decoder[PitchPoint] = deriveDecoder
