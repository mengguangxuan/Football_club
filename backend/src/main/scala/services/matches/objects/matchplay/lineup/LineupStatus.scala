package services.matches.objects

import services.tactics.objects.FormationPositionId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum LineupStatus:
  case OnField(slotId: FormationPositionId)
  case Substitute
  case Withdrawn
  case Dismissed

object LineupStatus:
  given Encoder[LineupStatus] = deriveEncoder
  given Decoder[LineupStatus] = deriveDecoder
