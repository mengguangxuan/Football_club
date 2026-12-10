package services.matches.objects

import services.squad.objects.Position
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class FormationSlot(id: String, position: Position, inPossession: PitchPoint, outOfPossession: PitchPoint)

object FormationSlot:
  given Encoder[FormationSlot] = deriveEncoder
  given Decoder[FormationSlot] = deriveDecoder
