package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

final case class Pass(touch: Touch, intendedReceiver: Option[AthleteId], target: Option[PitchPoint])
object Pass:
  given Encoder[Pass] = deriveEncoder
  given Decoder[Pass] = deriveDecoder
