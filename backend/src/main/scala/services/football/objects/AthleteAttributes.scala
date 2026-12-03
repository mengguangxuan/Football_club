package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class AthleteAttributes(passing: Int, pace: Int, tackling: Int, finishing: Int, positioning: Int, goalkeeping: Int)

object AthleteAttributes:
  given Encoder[AthleteAttributes] = deriveEncoder
  given Decoder[AthleteAttributes] = deriveDecoder
