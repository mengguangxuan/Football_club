package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

final case class BallControl(controller: Option[AthleteId])

object BallControl:
  given Encoder[BallControl] = deriveEncoder
  given Decoder[BallControl] = deriveDecoder
