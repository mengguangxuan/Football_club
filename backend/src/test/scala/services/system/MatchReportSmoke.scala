package services.system

import services.competition.objects.Standing
import cats.effect.IO
import io.circe.syntax.*
import services.matches.objects.*
import services.career.api.*
import services.matches.api.*
import SmokeData.*
import services.matches.objects.apiTypes.{StatCoverage, MatchReport}
import services.timeline.objects.ReadAt
import services.timeline.objects.apiTypes.RevisionPage
import services.timeline.api.GetRevisionPageMessage
import services.athlete.objects.Athlete
import services.dressingroom.objects.CoachConversation

private[system] object MatchReportSmoke:
  def verify(routes: SmokeRoutes, past: ReadAt, played: GrfMatchSmoke.Played): IO[Unit] =
    import routes.*
    val GrfMatchSmoke.Played(finished, result, firstSnapshot) = played
    for
      report <- send[GetMatchReportMessage, MatchReport]("getmatchreport", GetMatchReportMessage(world, fixture))
      historical <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, Some(firstSnapshot.revision)))
      _ <- reject("getmatchreport", GetMatchReportMessage(world, fixture, Some(firstSnapshot.revision)), 409)
      _ <- reject("getmatch", GetMatchMessage(world, fixture, Some(finished.revision + 1)), 404)
      fixed <- send[GetMatchReportMessage, MatchReport]("getmatchreport", GetMatchReportMessage(world, fixture, Some(finished.revision)))
      _ <- IO(assert(fixed == report))
      table <- read[Vector[Standing]]("getstandings", "seasonId" -> season.asJson)
      history <- send[GetRevisionPageMessage, RevisionPage]("getrevisionpage", GetRevisionPageMessage(world, -1, 100))
      players <- read[Vector[Athlete]]("getathletes", "ids" -> athletes.map(_.id).asJson)
      talks <- read[Vector[CoachConversation]]("getconversations", "teamId" -> home.asJson)
      prior <- read[Vector[CoachConversation]]("getconversations", "teamId" -> home.asJson, "revision" -> past.revision.asJson)
      _ <- IO {
        val analysis = report.players
        assert(analysis.size == 23 && report.revision == finished.revision)
        assert(report.schemaVersion == 8 && report.rulesVersion == 11 && report.build.nonEmpty)
        assert(report.coverage("passes") == StatCoverage.Partial)
        assert(report.openPlayMs > 0 && report.openPlayMs == report.contestedMs + report.teams.map(_.controlledMs).sum)
        assert(report.teams.forall(_.passing.attempts > 0))
        assert(report.coverage("shotLocations") == StatCoverage.Complete)
        assert(Vector("crosses", "possessionPhases", "counterAttacks", "turnoverConsequences")
          .forall(report.coverage(_) == StatCoverage.Partial))
        assert(report.coverage("insideBox") == StatCoverage.Complete)
        assert(Vector("aerialDuels", "takeOns", "multiDefender", "goalLineBlocks").forall(report.coverage(_) == StatCoverage.Partial))
        assert(Vector("shotsOnTarget", "woodwork", "saves", "blocks").forall(report.coverage(_) == StatCoverage.Partial))
        assert(Vector("tackles", "interceptions", "clearances", "duels").forall(report.coverage(_) == StatCoverage.Partial))
        assert(report.teams.head.defense.duels == report.teams.last.defense.duels)
        assert(analysis.exists(_.spatial.firstHalf.running.meters > 0))
        assert(analysis.exists(_.spatial.secondHalf.carryMeters > 0))
        assert(report.teams.forall(_.shape.firstHalf.widthMeters.exists(_ > 0)))
        assert(report.teams.forall(t => t.passContext.nearby.attempts <= t.passing.attempts))
        report.teams.foreach { t =>
          assert(t.movement.network.map(_.completed).sum == t.passing.completed)
          assert(t.movement.turnovers.size == t.openPlayTurnovers)
          assert(t.movement.passes.size == t.passing.attempts)
          val ids = analysis.filter(_.teamId == t.teamId).map(_.athleteId).toSet
          assert(t.movement.shotAttempts.size == t.shots)
          assert(t.movement.shotAttempts.forall(s => ids(s.shooter)))
          assert(t.movement.counterAttacks == t.movement.phases.count(_.counterAttack))
          assert(t.passContext.crosses.attempts == t.movement.passes.count(_.cross))
          assert(t.movement.passes.forall(p => ids(p.passer) && p.receiver.forall(ids)))
          assert(t.movement.turnovers.forall(v => ids(v.lostBy) && !ids(v.recoveredBy)))
        }
        assert(report.players.forall(p => p.shooting.attempts == p.recordedShots))
        assert(report.teams.forall(t => t.shooting.attempts == t.shots))
        assert(report.teams.map(_.teamId) == Vector(home, away))
        report.teams.zip(Vector(report.score.homeGoals, report.score.awayGoals)).foreach { (team, goals) =>
          val squad = analysis.filter(_.teamId == team.teamId)
          assert(team.shots == squad.map(_.recordedShots).sum)
          assert(team.discipline.foulsCommitted == squad.map(_.discipline.foulsCommitted).sum)
          assert(team.discipline.yellowCards == squad.map(_.discipline.yellowCards).sum)
          assert(team.discipline.straightReds == squad.map(_.discipline.straightReds).sum)
          assert(team.discipline.dismissals == squad.map(_.discipline.dismissals).sum)
          assert(team.discipline.offsides == squad.map(_.discipline.offsides).sum)
          assert(team.cornersAwarded >= 0)
          assert(goals == squad.map(_.recordedGoals).sum + team.uncreditedGoals + team.ownGoalsFor)
        }
        val byPlayer = analysis.map(player => player.athleteId -> player).toMap
        assert(byPlayer(homeRoster.head.id).playedMs == 5400000)
        assert(byPlayer(homeRoster(10).id).playedMs == 2700000 && byPlayer(substitute).playedMs == 2700000)
        assert(!byPlayer.contains(awayBench) && byPlayer(awayOff).playedMs == 5400000)
        val fitness = players.map(a => a.id -> a.condition.fitness).toMap
        assert(fitness(awayBench) == 80 && fitness(awayOff) == 68 && fitness(substitute) == 87)
        result.state match
          case MatchState.Finished(score, Some(detail)) =>
            assert(detail.clock.minute == 90)
            assert(score == report.score)
            assert(detail.currentPlan(home).exists(_.tactic == tactic))
            assert(detail.substitutions(home) == 1 && detail.substitutions(away) == 0)
            assert(detail.appearances.map(_.athleteId).toSet == byPlayer.keySet)
            assert(detail.events.count(_.fact == HalfTime) == 1)
            assert(detail.events.last.fact == FullTime)
            assert(table.find(_.teamId == home).exists(row => row.played == 1 && row.goalsFor == score.homeGoals))
          case _ => throw new AssertionError("Match did not finish with confirmed details")
        assert(history.entries.map(_.revision) == (0L to finished.revision).toVector)
        assert(talks == prior)
        assert(history.entries.find(_.revision == firstSnapshot.revision).exists(_.instant == firstSnapshot.instant))
        val detail = historical.state.asInstanceOf[MatchState.Playing].detail
        val fields = detail.asJson.asObject.get.keys.toSet
        assert(fields.intersect(Set("plans", "manager", "frames", "dismissed", "appearances", "physicsTick", "nextEvent", "build")).isEmpty)
        assert(detail.clock.asJson.asObject.get.keys.toSet == Set("matchTimeMs", "sequence"))
        assert(detail.clock.matchTimeMs == 2700000 && detail.phase == ManagerPhase.HalfTime)
        assert(detail.asJson.as[DetailedMatch] == Right(detail))
      }
    yield ()
