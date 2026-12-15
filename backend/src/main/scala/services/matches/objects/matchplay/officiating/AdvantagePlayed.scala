package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.TeamId

final case class AdvantagePlayed(teamId: TeamId)
object AdvantagePlayed:
  given Encoder[AdvantagePlayed] = deriveEncoder
  given Decoder[AdvantagePlayed] = deriveDecoder
