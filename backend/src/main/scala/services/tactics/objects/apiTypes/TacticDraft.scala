package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*

final case class TacticDraft(formation: Formation, instructions: TeamInstructions, entries: Vector[CoachTactic])

object TacticDraft:
  given Encoder[TacticDraft] = deriveEncoder
  given Decoder[TacticDraft] = deriveDecoder[TacticDraft]
    .validate(TacticDecoding.fields("formation", "instructions", "entries"), "Unknown draft field")
    .validate(_.downField("instructions").keys.exists(_.toSet == TeamInstructions.default.productElementNames.toSet),
      "A draft requires all 16 team instructions")
