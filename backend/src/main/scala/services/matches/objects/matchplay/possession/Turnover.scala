package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Turnover(
  before: TeamPossession,
  after: TeamPossession,
  lostPass: Option[Timed[Pass]],
  interception: Option[Timed[Touch]]
)

object Turnover:
  given Encoder[Turnover] = deriveEncoder
  given Decoder[Turnover] = deriveDecoder
