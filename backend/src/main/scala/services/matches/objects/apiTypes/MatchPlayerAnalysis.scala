package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

final case class MatchPlayerAnalysis(
  athleteId: AthleteId,
  teamId: TeamId,
  playedSeconds: Int,
  recordedGoals: Int,
  recordedShots: Option[Int],
  keyPasses: Option[Int],
  assists: Option[Int],
  passing: Option[PlayerPassing],
  recoveries: Option[Int],
  passLosses: Option[Int],
  interceptions: Option[Int],
  heatmap: Vector[Vector[Int]],
  field: Option[FieldStats],
  movement: Option[PlayerMovement],
  keeperDistribution: Option[KeeperDistribution],
  finalFitness: Option[Int]
)

object MatchPlayerAnalysis:
  given Encoder[MatchPlayerAnalysis] = deriveEncoder
  given Decoder[MatchPlayerAnalysis] = deriveDecoder
