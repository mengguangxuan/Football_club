package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Rule(
  target: Target,
  instruction: Instruction,
  tendency: Tendency,
  score: Option[ScoreState] = None)

object Rule:
  given Encoder[Rule] = deriveEncoder
  given Decoder[Rule] = deriveDecoder[Rule]
    .validate(TacticDecoding.fields("target", "instruction", "tendency", "score"), "Unknown Rule field")
