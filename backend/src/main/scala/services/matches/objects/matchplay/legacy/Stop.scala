package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.{AthleteId, TeamId}

final case class Stop(teamId: TeamId, athleteId: AthleteId)
object Stop:
  given Encoder[Stop] = deriveEncoder
  given Decoder[Stop] = deriveDecoder
