package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

final case class RestartTaken(kind: RestartKind, teamId: TeamId, taker: Option[AthleteId], at: Option[PitchPoint])
object RestartTaken:
  given Encoder[RestartTaken] = deriveEncoder
  given Decoder[RestartTaken] = deriveDecoder
