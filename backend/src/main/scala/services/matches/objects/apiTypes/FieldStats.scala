package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class FieldStats(
  touches: Int,
  fouls: Int,
  foulsWon: Int,
  yellows: Int,
  reds: Int,
  boxShots: Int,
  locatedShots: Int,
  passing: Option[PassProgress],
  finalThirdLeft: Int,
  finalThirdCentre: Int,
  finalThirdRight: Int
)

object FieldStats:
  given Encoder[FieldStats] = deriveEncoder
  given Decoder[FieldStats] = deriveDecoder
