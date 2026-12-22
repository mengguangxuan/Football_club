package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

final case class MatchPlayerAnalysis(
  athleteId: AthleteId,
  teamId: TeamId,
  playedMs: Int,
  recordedGoals: Int,
  recordedShots: Int,
  discipline: Discipline,
  defense: Defense,
  shooting: Shooting,
  passing: Passing,
  passContext: PassContext,
  spatial: ByHalf[PlayerSpatialStats]
)

object MatchPlayerAnalysis:
  given Encoder[MatchPlayerAnalysis] = deriveEncoder
  given Decoder[MatchPlayerAnalysis] = deriveDecoder
