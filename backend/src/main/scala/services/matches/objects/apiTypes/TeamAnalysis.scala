package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.TeamId

final case class TeamAnalysis(
  teamId: TeamId,
  shots: Int,
  ownGoalsFor: Int,
  uncreditedGoals: Int,
  attribution: StatCoverage,
  discipline: Discipline,
  cornersAwarded: Int,
  defense: Defense,
  shooting: Shooting,
  passing: Passing,
  controlledMs: Int,
  openPlayTurnovers: Int
)

object TeamAnalysis:
  given Encoder[TeamAnalysis] = deriveEncoder
  given Decoder[TeamAnalysis] = deriveDecoder
