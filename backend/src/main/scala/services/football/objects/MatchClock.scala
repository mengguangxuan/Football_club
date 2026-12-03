package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchClock(minute: Int, sequence: Int)

object MatchClock:
  given Encoder[MatchClock] = deriveEncoder
  given Decoder[MatchClock] = deriveDecoder
