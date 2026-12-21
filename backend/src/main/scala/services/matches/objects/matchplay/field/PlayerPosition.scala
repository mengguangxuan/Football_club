package services.matches.objects

import services.athlete.objects.AthleteId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PlayerPosition(athleteId: AthleteId, point: PitchPoint)

object PlayerPosition:
  given Encoder[PlayerPosition] = deriveEncoder
  given Decoder[PlayerPosition] = deriveDecoder
