package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Athlete(
  id: AthleteId,
  profile: AthleteProfile,
  attributes: AthleteAttributes,
  condition: AthleteCondition
)

object Athlete:
  given Encoder[Athlete] = deriveEncoder
  given Decoder[Athlete] = deriveDecoder
