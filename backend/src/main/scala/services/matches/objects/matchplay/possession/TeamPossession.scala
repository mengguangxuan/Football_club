package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

final case class TeamPossession(
  teamId: TeamId,
  startStep: Int,
  endStep: Int,
  firstController: AthleteId,
  lastController: AthleteId
)

object TeamPossession:
  given Encoder[TeamPossession] = deriveEncoder
  given Decoder[TeamPossession] = deriveDecoder
