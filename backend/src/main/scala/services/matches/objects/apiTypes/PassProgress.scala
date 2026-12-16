package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PassProgress(
  defensive: ZonePassing,
  middle: ZonePassing,
  attacking: ZonePassing,
  closeOpponent: ZonePassing,
  located: Int,
  forward: Int,
  progressive: Int,
  wideIntoBox: Int,
  centralIntoBox: Int
)

object PassProgress:
  given Encoder[PassProgress] = deriveEncoder
  given Decoder[PassProgress] = deriveDecoder
