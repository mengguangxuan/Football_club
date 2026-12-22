package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

/** Confirmed decisions and actual dismissals. A second caution is not a straight red. */
final case class Discipline(
  foulsCommitted: Int,
  yellowCards: Int,
  straightReds: Int,
  dismissals: Int,
  offsides: Int
)

object Discipline:
  given Encoder[Discipline] = deriveEncoder
  given Decoder[Discipline] = deriveDecoder[Discipline].emap { d =>
    Either.cond(d.foulsCommitted >= 0 && d.yellowCards >= 0 && d.straightReds >= 0 &&
      d.dismissals >= 0 && d.offsides >= 0, d, "Negative referee count")
  }
