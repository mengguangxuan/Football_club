package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.TeamId

final case class TeamPossessionStats(teamId: TeamId, periods: Int, steps: Int, turnovers: Int)

object TeamPossessionStats:
  given Encoder[TeamPossessionStats] = deriveEncoder
  given Decoder[TeamPossessionStats] = deriveDecoder
