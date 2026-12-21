package services.competition.objects

import services.squad.objects.TeamId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Standing(
  teamId: TeamId,
  played: Int,
  won: Int,
  drawn: Int,
  lost: Int,
  goalsFor: Int,
  goalsAgainst: Int,
  points: Int
)

object Standing:
  given Encoder[Standing] = deriveEncoder
  given Decoder[Standing] = deriveDecoder
