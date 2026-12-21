package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

final case class PlayerMotion(athleteId: AthleteId, displacement: PitchDirection)

object PlayerMotion:
  given Encoder[PlayerMotion] = deriveEncoder
  given Decoder[PlayerMotion] = deriveDecoder
