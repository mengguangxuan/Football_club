package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.{AthleteId, TeamId}

final case class PlayerTracking(athleteId: AthleteId, teamId: TeamId, movement: Option[PlayerMovement],
  heatmap: Vector[Vector[Int]])

object PlayerTracking:
  given Encoder[PlayerTracking] = deriveEncoder
  given Decoder[PlayerTracking] = deriveDecoder
