package services.squad.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.{AthleteId, Position}
import services.tactics.objects.FormationPositionId

final case class SlotDepth(slotId: FormationPositionId, position: Position,
    candidates: Vector[AthleteId], assigned: Option[AthleteId])

object SlotDepth:
  given Encoder[SlotDepth] = deriveEncoder
  given Decoder[SlotDepth] = deriveDecoder
