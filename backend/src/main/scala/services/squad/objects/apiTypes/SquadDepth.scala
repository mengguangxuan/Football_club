package services.squad.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.apiTypes.PositionSuitability
import services.tactics.objects.FormationPositionId

final case class SquadDepth(slots: Vector[SlotDepth], covered: Int, vacancies: Vector[FormationPositionId],
    assessments: Vector[PositionSuitability])

object SquadDepth:
  given Encoder[SquadDepth] = deriveEncoder
  given Decoder[SquadDepth] = deriveDecoder
