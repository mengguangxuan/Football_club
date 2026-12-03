package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PossessionInstructions(passing: PassingStyle, focus: ProgressionFocus)

object PossessionInstructions:
  given Encoder[PossessionInstructions] = deriveEncoder
  given Decoder[PossessionInstructions] = deriveDecoder
