package services.squad.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.CoachAppointment

final case class SquadAt(coach: Option[CoachAppointment], members: Set[AthleteId], available: Set[AthleteId])

object SquadAt:
  given Encoder[SquadAt] = deriveEncoder
  given Decoder[SquadAt] = deriveDecoder
