package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PassContext(
  defensive: PassGroup,
  middle: PassGroup,
  attacking: PassGroup,
  nearby: PassGroup,
  crosses: PassGroup
)

object PassContext:
  given Encoder[PassContext] = deriveEncoder
  given Decoder[PassContext] = deriveDecoder
