package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Shot(touch: Touch, target: Option[ShotTarget])
object Shot:
  given Encoder[Shot] = deriveEncoder
  given Decoder[Shot] = deriveDecoder
