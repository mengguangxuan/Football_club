package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class BallMovement[Player](
  passes: Vector[PassAttempt[Player]], network: Vector[PassLink[Player]],
  turnovers: Vector[Turnover[Player]], shotAttempts: Vector[ShotAttempt[Player]],
  phases: Vector[PossessionPhase], counterAttacks: Int
)

object BallMovement:
  given [Player: Encoder]: Encoder[BallMovement[Player]] = deriveEncoder
  given [Player: Decoder]: Decoder[BallMovement[Player]] = deriveDecoder
