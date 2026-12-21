package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Tactic(
  id: TacticId,
  version: Int,
  formation: Formation,
  instructions: TeamInstructions
)

object Tactic:
  given Encoder[Tactic] = deriveEncoder
  given Decoder[Tactic] = deriveDecoder[Tactic]
    .validate(c => c.keys.exists(_.toSet == Set("id", "version", "formation", "instructions")),
      "Unsupported Tactic fields. Use the current GRF tactic format.")
