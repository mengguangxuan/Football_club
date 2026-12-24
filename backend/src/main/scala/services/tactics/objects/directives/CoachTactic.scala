package services.tactics.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class CoachTactic(
  id: CoachTacticId, name: String, instruction: String,
  rules: Vector[Rule], runLimits: Vector[RunLimit])

object CoachTactic:
  given Encoder[CoachTactic] = deriveEncoder
  given Decoder[CoachTactic] = deriveDecoder[CoachTactic].validate(
    TacticDecoding.fields("id", "name", "instruction", "rules", "runLimits"), "Unknown coaching entry field")
