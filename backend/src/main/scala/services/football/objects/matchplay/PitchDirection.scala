package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PitchDirection(dx: Double, dy: Double)

object PitchDirection:
  given Encoder[PitchDirection] = deriveEncoder
  given Decoder[PitchDirection] = deriveDecoder
