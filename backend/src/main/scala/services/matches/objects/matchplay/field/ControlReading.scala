package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class ControlReading(control: BallControl, phase: PlayPhase)

object ControlReading:
  given Encoder[ControlReading] = deriveEncoder
  given Decoder[ControlReading] = deriveDecoder
