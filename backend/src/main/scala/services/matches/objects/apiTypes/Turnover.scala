package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Turnover[Player](
  lostBy: Player, recoveredBy: Player, cause: TurnoverCause,
  loss: BallSample, recovery: BallSample, highRecovery: Boolean,
  opponentPhase: Int, shotsAgainst: Int, goalAgainst: Boolean, counterAttack: Boolean
)

object Turnover:
  given [Player: Encoder]: Encoder[Turnover[Player]] = deriveEncoder
  given [Player: Decoder]: Decoder[Turnover[Player]] = deriveDecoder
