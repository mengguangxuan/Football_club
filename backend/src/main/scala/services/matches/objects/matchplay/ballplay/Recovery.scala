package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

final case class Recovery(teamId: TeamId, athleteId: AthleteId)
object Recovery:
  given Encoder[Recovery] = deriveEncoder
  given Decoder[Recovery] = deriveDecoder
