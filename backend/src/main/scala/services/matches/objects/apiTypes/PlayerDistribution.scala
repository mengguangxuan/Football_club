package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.{AthleteId, TeamId}

final case class PlayerDistribution(athleteId: AthleteId, teamId: TeamId, passing: Option[PlayerPassing])

object PlayerDistribution:
  given Encoder[PlayerDistribution] = deriveEncoder
  given Decoder[PlayerDistribution] = deriveDecoder
