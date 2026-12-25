package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import cats.data.NonEmptyVector

enum TacticReview:
  case Rejected(problems: NonEmptyVector[TacticProblem])
  case Ready(candidate: Tactic, notices: Vector[TacticNotice],
    directives: TacticalDirectives, sources: DirectiveSources)

object TacticReview:
  given Encoder[TacticReview] = deriveEncoder
  given Decoder[TacticReview] = deriveDecoder[TacticReview]
