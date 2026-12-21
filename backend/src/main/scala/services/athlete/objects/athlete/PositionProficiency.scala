package services.athlete.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PositionProficiency(position: Position, proficiency: Int)

object PositionProficiency:
  given Encoder[PositionProficiency] = deriveEncoder
  given Decoder[PositionProficiency] = deriveDecoder
