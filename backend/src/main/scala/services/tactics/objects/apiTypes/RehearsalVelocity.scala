package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

/** Metres per second along the board axes, signed for both teams. */
final case class RehearsalVelocity(x: Double, y: Double)

object RehearsalVelocity:
  given Encoder[RehearsalVelocity] = deriveEncoder
  given Decoder[RehearsalVelocity] = deriveDecoder
