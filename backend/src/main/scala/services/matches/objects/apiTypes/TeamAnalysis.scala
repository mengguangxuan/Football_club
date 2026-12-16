package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.matches.objects.*
import services.squad.objects.TeamId

final case class TeamAnalysis(
  teamId: TeamId,
  halfTimeGoals: Option[Int],
  field: Option[FieldStats],
  cornerSetups: Option[Int],
  highPress: Option[HighPressSamples],
  defensiveLine: Option[Double],
  recoveries: Option[Vector[PitchPoint]],
  losses: Option[Vector[TurnoverImpact]]
)

object TeamAnalysis:
  given Encoder[TeamAnalysis] = deriveEncoder
  given Decoder[TeamAnalysis] = deriveDecoder
