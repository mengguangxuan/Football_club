package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class BallMotion(
  position: PitchPoint,
  height: Option[Double],
  displacement: Option[PitchDirection],
  verticalDisplacement: Option[Double]
)

object BallMotion:
  given Encoder[BallMotion] = deriveEncoder
  given Decoder[BallMotion] = deriveDecoder[BallMotion].or(
    summon[Decoder[PitchPoint]].map(point => BallMotion(point, None, None, None))
  )
