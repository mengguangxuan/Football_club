package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class ShotAttempt[Player](
  shooter: Player, start: BallSample, result: ShotOutcome,
  woodwork: Boolean, multiDefender: Boolean, phaseIndex: Option[Int]
)

object ShotAttempt:
  given [Player: Encoder]: Encoder[ShotAttempt[Player]] = deriveEncoder
  given [Player: Decoder]: Decoder[ShotAttempt[Player]] = deriveDecoder
