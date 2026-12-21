package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchFrame(
  clock: MatchClock,
  ball: PitchPoint,
  ballHeight: Option[Double],
  players: Vector[PlayerPosition]
)

object MatchFrame:
  given Encoder[MatchFrame] = deriveEncoder
  given Decoder[MatchFrame] = deriveDecoder
