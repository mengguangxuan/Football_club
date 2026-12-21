package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

final case class Foul(teamId: TeamId, offender: Option[AthleteId], victim: Option[AthleteId], at: Option[PitchPoint])
object Foul:
  given Encoder[Foul] = deriveEncoder
  given Decoder[Foul] = deriveDecoder
