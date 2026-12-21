package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchClock(matchTimeMs: Int, sequence: Int):
  def minute: Int = matchTimeMs / 60000
  def second: Int = matchTimeMs / 1000 % 60
  def millisecond: Int = matchTimeMs % 1000

object MatchClock:
  given Encoder[MatchClock] = deriveEncoder
  given Decoder[MatchClock] = deriveDecoder
