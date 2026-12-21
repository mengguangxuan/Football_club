package services.competition.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PointsRule(win: Int, draw: Int, loss: Int)

object PointsRule:
  given Encoder[PointsRule] = deriveEncoder
  given Decoder[PointsRule] = deriveDecoder
