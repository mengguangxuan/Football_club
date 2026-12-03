package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchFrame(
  clock: MatchClock,
  homePlan: Int,
  awayPlan: Int,
  ball: PitchPoint,
  players: Vector[PlayerPosition]
)

object MatchFrame:
  given Encoder[MatchFrame] = deriveEncoder
  given Decoder[MatchFrame] = deriveDecoder
