package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class DefensiveInstructions(block: DefensiveBlock, pressing: PressingTrigger)

object DefensiveInstructions:
  given Encoder[DefensiveInstructions] = deriveEncoder
  given Decoder[DefensiveInstructions] = deriveDecoder
