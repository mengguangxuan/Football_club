package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum RivalryFocus:
  case Possession, TacticalRole

object RivalryFocus:
  given Encoder[RivalryFocus] = deriveEncoder
  given Decoder[RivalryFocus] = deriveDecoder
