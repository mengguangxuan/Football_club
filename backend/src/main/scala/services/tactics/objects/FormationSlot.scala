package services.tactics.objects

import services.athlete.objects.Position
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class FormationSlot(id: FormationPositionId, position: Position, point: FormationPoint)

object FormationSlot:
  given Encoder[FormationSlot] = deriveEncoder
  given Decoder[FormationSlot] = deriveDecoder[FormationSlot]
    .validate(c => c.keys.exists(_.toSet == Set("id", "position", "point")),
      "Unsupported FormationSlot fields. Use the current GRF tactic format.")
