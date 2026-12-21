package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum LineupStatus:
  case OnField(slotId: String)
  case Substitute
  case Withdrawn
  case Dismissed

object LineupStatus:
  given Encoder[LineupStatus] = deriveEncoder
  given Decoder[LineupStatus] = deriveDecoder
