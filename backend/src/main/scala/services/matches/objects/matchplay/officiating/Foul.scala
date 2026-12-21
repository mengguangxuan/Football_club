package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

final case class Foul(teamId: TeamId, offender: AthleteId, victim: Option[AthleteId])
object Foul:
  given Encoder[Foul] = deriveEncoder
  given Decoder[Foul] = deriveDecoder
