package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Clearance(touch: Touch)
object Clearance:
  given Encoder[Clearance] = deriveEncoder
  given Decoder[Clearance] = deriveDecoder
