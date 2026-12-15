package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class KeyPass(pass: Timed[Pass], shot: Timed[Shot])

object KeyPass:
  given Encoder[KeyPass] = deriveEncoder
  given Decoder[KeyPass] = deriveDecoder
