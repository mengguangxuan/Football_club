package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.{AthleteId, TeamId}

final case class Pressure(teamId: TeamId, presser: AthleteId, target: AthleteId)
object Pressure:
  given Encoder[Pressure] = deriveEncoder
  given Decoder[Pressure] = deriveDecoder
