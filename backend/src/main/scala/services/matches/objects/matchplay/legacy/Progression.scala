package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.{AthleteId, TeamId}

final case class Progression(teamId: TeamId, passer: AthleteId, receiver: AthleteId)
object Progression:
  given Encoder[Progression] = deriveEncoder
  given Decoder[Progression] = deriveDecoder
