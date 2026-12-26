package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

/** A shot at the instant of contact. Only a Goal changes the score. */
final case class Shot(teamId: TeamId, shooter: AthleteId)
object Shot:
  given Encoder[Shot] = deriveEncoder
  given Decoder[Shot] = deriveDecoder
