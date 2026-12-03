package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Formation(slots: Vector[FormationSlot])

object Formation:
  given Encoder[Formation] = deriveEncoder
  given Decoder[Formation] = deriveDecoder
