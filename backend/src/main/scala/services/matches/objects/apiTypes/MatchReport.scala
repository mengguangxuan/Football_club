package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

import services.matches.objects.MatchResult

final case class MatchReport(
  schemaVersion: Int,
  rulesVersion: Int,
  build: String,
  revision: Long,
  score: MatchResult,
  halfTime: MatchResult,
  coverage: Map[String, StatCoverage],
  players: Vector[MatchPlayerAnalysis],
  teams: Vector[TeamAnalysis]
)

object MatchReport:
  private[matches] val coverageV1 = Map("goals" -> StatCoverage.Complete,
    "shots" -> StatCoverage.Complete, "shotsOnTarget" -> StatCoverage.NotCollected)
  given Encoder[MatchReport] = deriveEncoder
  given Decoder[MatchReport] = deriveDecoder
