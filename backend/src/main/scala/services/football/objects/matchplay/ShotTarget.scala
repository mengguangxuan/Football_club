package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

// Pitch coordinates at the goal line, with height in metres.
final case class ShotTarget(x: Double, y: Double, z: Double)

object ShotTarget:
  given Encoder[ShotTarget] = deriveEncoder
  given Decoder[ShotTarget] = deriveDecoder
