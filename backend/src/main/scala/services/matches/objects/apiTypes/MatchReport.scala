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
  teams: Vector[TeamAnalysis],
  openPlayMs: Int,
  contestedMs: Int
)

object MatchReport:
  private[matches] val schemaVersion = 8
  private[matches] val rulesVersion = 11
  private[matches] val expectedCoverage = Vector("goals", "shots", "foulsCommitted", "yellowCards",
    "straightReds", "dismissals", "offsides", "cornersAwarded", "insideBox", "shotLocations").map(_ -> StatCoverage.Complete).toMap ++
    Vector("crosses", "possessionPhases", "counterAttacks", "turnoverConsequences",
      "running", "positionHeat", "carries", "simulatedFatigue", "teamShape", "passThirds", "nearbyOpponent",
      "passNetwork", "passLocations", "progressivePasses", "turnoverLocations",
      "aerialDuels", "takeOns", "multiDefender", "goalLineBlocks",
      "tackles", "interceptions", "clearances", "duels",
      "shotsOnTarget", "woodwork", "blocks", "saves", "touches", "passes", "keyPasses", "assists", "possession", "openPlayTurnovers")
      .map(_ -> StatCoverage.Partial)
  given Encoder[MatchReport] = deriveEncoder
  given Decoder[MatchReport] = deriveDecoder
