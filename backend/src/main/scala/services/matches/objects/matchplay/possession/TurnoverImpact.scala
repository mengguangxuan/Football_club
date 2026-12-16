package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class TurnoverImpact(
  turnover: Turnover,
  afterCarry: Option[Boolean],
  at: Option[PitchPoint],
  shots: Vector[Timed[Shot]],
  goal: Option[Timed[Goal]]
)

object TurnoverImpact:
  given Encoder[TurnoverImpact] = deriveEncoder
  given Decoder[TurnoverImpact] = deriveDecoder
