package services.tactics.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Formation(slots: Vector[FormationSlot])

object Formation:
  given Encoder[Formation] = deriveEncoder
  given Decoder[Formation] = deriveDecoder[Formation]
    .validate(c => c.keys.exists(_.toSet == Set("slots")),
      "Unsupported Formation fields. Use the current GRF tactic format.")
