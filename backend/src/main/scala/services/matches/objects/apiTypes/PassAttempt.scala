package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PassAttempt[Player](
  passer: Player, receiver: Option[Player], result: PassOutcome,
  start: BallSample, finish: Option[BallSample], nearbyOpponent: Boolean, cross: Boolean
)

object PassAttempt:
  given [Player: Encoder]: Encoder[PassAttempt[Player]] = deriveEncoder
  given [Player: Decoder]: Decoder[PassAttempt[Player]] = deriveDecoder
