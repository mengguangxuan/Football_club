package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.FormationPoint

final case class TacticRehearsal(
    situation: SituationPreview, ball: Option[FormationPoint], paths: Vector[RehearsalPath],
    heldDrops: Vector[DropDeepHold])

object TacticRehearsal:
  given Encoder[TacticRehearsal] = deriveEncoder
  given Decoder[TacticRehearsal] = deriveDecoder
