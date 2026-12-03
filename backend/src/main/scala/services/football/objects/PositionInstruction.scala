package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PositionInstruction(slotId: String, duty: Duty)

object PositionInstruction:
  given Encoder[PositionInstruction] = deriveEncoder
  given Decoder[PositionInstruction] = deriveDecoder
