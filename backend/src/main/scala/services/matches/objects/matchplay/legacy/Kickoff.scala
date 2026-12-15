package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.TeamId

final case class Kickoff(teamId: TeamId)
object Kickoff:
  given Encoder[Kickoff] = deriveEncoder
  given Decoder[Kickoff] = deriveDecoder
