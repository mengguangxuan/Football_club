package services.matches.objects

import services.athlete.objects.AthleteId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class LineupAssignment(slotId: String, athleteId: AthleteId)

object LineupAssignment:
  given Encoder[LineupAssignment] = deriveEncoder
  given Decoder[LineupAssignment] = deriveDecoder
