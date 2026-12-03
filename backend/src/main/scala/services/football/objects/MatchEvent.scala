package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchEvent(clock: MatchClock, action: MatchAction)

object MatchEvent:
  given Encoder[MatchEvent] = deriveEncoder
  given Decoder[MatchEvent] = deriveDecoder
