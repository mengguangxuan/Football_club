package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import cats.data.NonEmptyVector

final case class DirectiveSources(rules: Vector[NonEmptyVector[RuleRef]], limits: Vector[NonEmptyVector[LimitRef]])

object DirectiveSources:
  given Encoder[DirectiveSources] = deriveEncoder
  given Decoder[DirectiveSources] = deriveDecoder[DirectiveSources]
