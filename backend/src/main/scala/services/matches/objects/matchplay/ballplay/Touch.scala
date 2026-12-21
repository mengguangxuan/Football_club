package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

final case class Touch(by: AthleteId, at: Option[PitchPoint], kind: TouchKind)
object Touch:
  given Encoder[Touch] = deriveEncoder
  given Decoder[Touch] = deriveDecoder
