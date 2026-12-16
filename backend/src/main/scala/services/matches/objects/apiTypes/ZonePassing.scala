package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class ZonePassing(
  attempts: Int,
  resolved: Int,
  completed: Int
)

object ZonePassing:
  given Encoder[ZonePassing] = deriveEncoder
  given Decoder[ZonePassing] = deriveDecoder
