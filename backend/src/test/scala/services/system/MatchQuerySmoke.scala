package services.system

import cats.effect.IO
import services.matches.api.*
import services.matches.objects.*
import services.matches.objects.apiTypes.*
import SmokeData.*

private[system] object MatchQuerySmoke:
  def verify(routes: SmokeRoutes, report: MatchReport): IO[Unit] =
    import routes.*
    val selected = report.players.last
    for
      outcomes <- send[GetPassOutcomesMessage, Vector[PassOutcome]]("getpassoutcomes", GetPassOutcomesMessage(world, fixture))
      scoring <- send[GetScoringRelationsMessage, ScoringRelations]("getscoringrelations", GetScoringRelationsMessage(world, fixture))
      periods <- send[GetPossessionsMessage, Vector[TeamPossession]]("getpossessions", GetPossessionsMessage(world, fixture))
      losses <- send[GetTurnoversMessage, Vector[TurnoverImpact]]("getturnovers", GetTurnoversMessage(world, fixture))
      moves <- send[GetPlayerMovementMessage, Vector[PlayerTracking]]("getplayermovement", GetPlayerMovementMessage(world, fixture))
      network <- send[GetPassingNetworkMessage, Vector[PlayerDistribution]]("getpassingnetwork", GetPassingNetworkMessage(world, fixture))
      players <- send[GetPlayerMatchStatsMessage, Vector[MatchPlayerAnalysis]]("getplayermatchstats",
        GetPlayerMatchStatsMessage(world, fixture, Some(selected.athleteId)))
      teams <- send[GetTeamMatchStatsMessage, Vector[TeamAnalysis]]("getteammatchstats",
        GetTeamMatchStatsMessage(world, fixture, Some(away)))
      ownPeriods <- send[GetPossessionsMessage, Vector[TeamPossession]]("getpossessions",
        GetPossessionsMessage(world, fixture, Some(home)))
      _ <- reject("getpossessions", GetPossessionsMessage(world, MatchId("missing")), 404)
    yield
      assert(ownPeriods == periods.filter(_.teamId == home))
      assert(players == Vector(selected) && teams == report.teams.filter(_.teamId == away))
      assert(network == report.players.map(p => PlayerDistribution(p.athleteId, p.teamId, p.passing)))
      assert(moves == report.players.map(p => PlayerTracking(p.athleteId, p.teamId, p.movement, p.heatmap)))
      assert(outcomes.size == network.flatMap(_.passing).map(_.attempts).sum)
      assert(scoring.assists.size == report.players.flatMap(_.assists).sum)
      assert(scoring.keyPasses.size == report.players.flatMap(_.keyPasses).sum)
      report.possession.foreach { side =>
        assert(periods.count(_.teamId == side.teamId) == side.periods)
        val lost = losses.filter(_.turnover.before.teamId == side.teamId)
        assert(lost.size == side.turnovers && report.teams.find(_.teamId == side.teamId).flatMap(_.losses).contains(lost))
      }
