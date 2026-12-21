package services.system

import services.competition.objects.Standing
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import services.matches.objects.*
import services.career.api.*
import services.matches.api.*
import SmokeData.*
import services.matches.objects.apiTypes.{StatCoverage, MatchReport}
import services.career.objects.{CareerSnapshot, CareerTimeline}

private[system] object MatchReportSmoke:
  def verify(routes: SmokeRoutes, past: CareerSnapshot, played: GrfMatchSmoke.Played): IO[Unit] =
    import routes.*
    val GrfMatchSmoke.Played(finished, result, firstSnapshot) = played
    for
      report <- send[GetMatchReportMessage, MatchReport]("getmatchreport", GetMatchReportMessage(world, fixture))
      table <- send[GetStandingsMessage, Vector[Standing]]("getstandings", GetStandingsMessage(world, season, None))
      history <- send[GetWorldHistoryMessage, CareerTimeline]("getworldhistory", GetWorldHistoryMessage(world, -1, 100))
      _ <- IO {
        val analysis = report.players
        assert(analysis.size == 23 && report.revision == finished.revision)
        assert(report.schemaVersion == 1 && report.rulesVersion == 1 && report.build.nonEmpty)
        assert(report.coverage("shotsOnTarget") == StatCoverage.NotCollected)
        assert(report.teams.map(_.teamId) == Vector(home, away))
        report.teams.zip(Vector(report.score.homeGoals, report.score.awayGoals)).foreach { (team, goals) =>
          val squad = analysis.filter(_.teamId == team.teamId)
          assert(team.shots == squad.map(_.recordedShots).sum)
          assert(goals == squad.map(_.recordedGoals).sum + team.uncreditedGoals + team.ownGoalsFor)
        }
        val byPlayer = analysis.map(player => player.athleteId -> player).toMap
        assert(byPlayer(homeRoster.head.id).playedMs == 5400000)
        assert(byPlayer(homeRoster(10).id).playedMs == 2700000 && byPlayer(substitute).playedMs == 2700000)
        assert(!byPlayer.contains(awayOff) && byPlayer(awayBench).playedMs == 5400000)
        val fitness = history.frames.last.state.athletes.map(a => a.id -> a.condition.fitness).toMap
        assert(fitness(awayOff) == 80 && fitness(awayBench) == 68 && fitness(substitute) == 87)
        result.state match
          case MatchState.Finished(score, Some(detail)) =>
            assert(detail.clock.minute == 90)
            assert(detail.frames.isEmpty && score == report.score)
            assert(detail.plans(2).tactic == tactic)
            assert(detail.substitutionsHome == 1 && detail.substitutionsAway == 0)
            assert(detail.appearances == byPlayer.keySet)
            assert(detail.events.count(_.fact == HalfTime) == 1)
            assert(detail.events.last.fact == FullTime)
            assert(table.find(_.teamId == home).exists(row => row.played == 1 && row.goalsFor == score.homeGoals))
          case _ => throw new AssertionError("Match did not finish with replay details")
        assert(history.frames.map(_.revision) == (0L to finished.revision).toVector)
        assert(history.frames.last.state.conversations == past.state.conversations)
        assert(history.frames.find(_.revision == firstSnapshot.revision).contains(firstSnapshot))
        verifyLegacyDetail(firstSnapshot)
      }
    yield ()

  private def verifyLegacyDetail(firstSnapshot: CareerSnapshot): Unit =
    val firstDetail = firstSnapshot.state.matches.find(_.id == fixture).get.state match
      case MatchState.Playing(detail) => detail
      case _ => throw new AssertionError("Expected an active match after the first segment")
    val oldClock = Json.obj("minute" -> Json.fromInt(14), "sequence" -> Json.fromInt(1))
    assert(oldClock.as[MatchClock] == Right(MatchClock(14, 1)))
    val oldDetail = firstDetail.asJson.mapObject(_.remove("manager").add("simulation", "Grf".asJson)
      .add("field", Json.obj()).add("shotTrackingComplete", true.asJson))
    assert(oldDetail.as[DetailedMatch] == Right(firstDetail.copy(manager = None)))
