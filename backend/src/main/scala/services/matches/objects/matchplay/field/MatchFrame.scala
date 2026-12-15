package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchFrame(
  clock: MatchClock,
  homePlan: Int,
  awayPlan: Int,
  ball: BallMotion,
  players: Vector[PlayerPosition],
  motion: Option[Vector[PlayerMotion]] = None,
  control: Option[BallControl] = None,
  phase: Option[PlayPhase] = None,
  engineStep: Option[Int] = None,
  intermediate: Option[Vector[ControlReading]] = None
)

object MatchFrame:
  given Encoder[MatchFrame] = deriveEncoder
  given Decoder[MatchFrame] = deriveDecoder
