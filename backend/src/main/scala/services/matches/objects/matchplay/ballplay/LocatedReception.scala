package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

final case class LocatedReception(
  pass: Timed[Pass],
  receiver: AthleteId,
  at: PitchPoint
)

object LocatedReception:
  given Encoder[LocatedReception] = deriveEncoder
  given Decoder[LocatedReception] = deriveDecoder
