package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.timeline.objects.ReadAt

final case class SituationPreview(at: ReadAt, evaluations: Vector[RuleEvaluation],
  preferences: Vector[ActionPreference], constraints: Vector[BoardConstraint], gaps: Vector[TargetUse])

object SituationPreview:
  given Encoder[SituationPreview] = deriveEncoder
  given Decoder[SituationPreview] = deriveDecoder[SituationPreview]
