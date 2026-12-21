package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

final case class Substitution(teamId: TeamId, outgoing: Vector[AthleteId], incoming: Vector[AthleteId])
object Substitution:
  given Encoder[Substitution] = deriveEncoder
  given Decoder[Substitution] = deriveDecoder
