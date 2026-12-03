package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Tactic(
  id: TacticId,
  version: Int,
  formation: Formation,
  instructions: TeamInstructions,
  positions: Vector[PositionInstruction]
)

object Tactic:
  given Encoder[Tactic] = deriveEncoder
  given Decoder[Tactic] = deriveDecoder
