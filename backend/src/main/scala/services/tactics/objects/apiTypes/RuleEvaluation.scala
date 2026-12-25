package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.athlete.objects.AthleteId

final case class RuleEvaluation(rule: RuleRef, player: AthleteId, action: String,
  status: EvaluationStatus, reasons: Vector[String])

object RuleEvaluation:
  given Encoder[RuleEvaluation] = deriveEncoder
  given Decoder[RuleEvaluation] = deriveDecoder[RuleEvaluation]
