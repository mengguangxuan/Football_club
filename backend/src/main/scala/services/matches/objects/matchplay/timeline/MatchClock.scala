package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchClock(minute: Int, sequence: Int, second: Option[Int] = None, millisecond: Option[Int] = None)

object MatchClock:
  given Encoder[MatchClock] = deriveEncoder
  given Decoder[MatchClock] = deriveDecoder
