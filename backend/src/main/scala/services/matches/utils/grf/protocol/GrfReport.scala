package services.matches.utils.grf.protocol

import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder
import services.matches.objects.apiTypes.{BallMovement, Defense, Discipline, Passing, Shooting, StatCoverage}

private[matches] final case class GrfReport(
  schemaVersion: Int, rulesVersion: Int, score: Vector[Int], halfTime: Vector[Int],
  events: Vector[GrfEvent], players: Vector[GrfReport.Player], teams: Vector[GrfReport.Team],
  coverage: Map[String, StatCoverage], openPlayMs: Int, contestedMs: Int
)

private[matches] object GrfReport:
  final case class Player(side: Int, squadIndex: Int, playedMs: Int, goals: Int, shots: Int,
      discipline: Discipline, defense: Defense, shooting: Shooting, passing: Passing)
  object Player:
    given Decoder[Player] = deriveDecoder

  final case class Team(side: Int, shots: Int, ownGoalsFor: Int, uncreditedGoals: Int,
      attribution: StatCoverage, discipline: Discipline, cornersAwarded: Int, defense: Defense, shooting: Shooting, passing: Passing,
      controlledMs: Int, openPlayTurnovers: Int, movement: BallMovement[Int])
  object Team:
    given Decoder[Team] = deriveDecoder

  given Decoder[GrfReport] = deriveDecoder
