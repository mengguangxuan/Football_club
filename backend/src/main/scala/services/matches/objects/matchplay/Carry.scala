package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.{AthleteId, TeamId}

final case class Carry(teamId: TeamId, athleteId: AthleteId, direction: PitchDirection)
object Carry:
  given Encoder[Carry] = deriveEncoder
  given Decoder[Carry] = deriveDecoder
