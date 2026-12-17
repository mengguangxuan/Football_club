package services.system

import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import services.matches.objects.*
import services.career.api.*
import services.matches.api.*
import SmokeData.*
import services.matches.objects.apiTypes.{MatchPlayerAnalysis, MatchReport}
import services.career.objects.{CareerSnapshot, CareerTimeline, Standing}

private[system] object MatchReportSmoke:
  def verify(routes: SmokeRoutes, past: CareerSnapshot, played: GrfMatchSmoke.Played): IO[Unit] =
    import routes.*
    val GrfMatchSmoke.Played(finished, result, firstSnapshot, firstPlayback) = played
    for
      laterPlayback <- send[GetMatchPlaybackMessage, Vector[MatchFrame]]("getmatchplayback",
        GetMatchPlaybackMessage(world, fixture, 45, 90))
      allPlayback <- send[GetMatchPlaybackMessage, Vector[MatchFrame]]("getmatchplayback",
        GetMatchPlaybackMessage(world, fixture, 0, 90))
      analysis <- send[GetMatchAnalysisMessage, Vector[MatchPlayerAnalysis]]("getmatchanalysis", GetMatchAnalysisMessage(world, fixture))
      report <- send[GetMatchReportMessage, MatchReport]("getmatchreport", GetMatchReportMessage(world, fixture))
      _ <- MatchQuerySmoke.verify(routes, report)
      table <- send[GetStandingsMessage, Vector[Standing]]("getstandings", GetStandingsMessage(world, season, None))
      history <- send[GetWorldHistoryMessage, CareerTimeline]("getworldhistory", GetWorldHistoryMessage(world, -1, 100))
      _ <- IO {
        assert(allPlayback == firstPlayback ++ laterPlayback)
        assert(report.players == analysis && report.possession.map(_.teamId) == Vector(home, away))
        assert(report.possession.forall(t => t.periods > 0 && t.steps >= t.periods && t.turnovers <= t.periods))
        assert(report.possession.map(_.steps).sum <= allPlayback.last.engineStep.get)
        assert(report.teams.map(_.teamId) == Vector(home, away))
        report.teams.zip(report.possession).foreach { (team, possession) =>
          val squad = analysis.filter(_.teamId == team.teamId)
          val field = team.field.get
          val p = field.passing.get
          assert(team.halfTimeGoals.isDefined && team.defensiveLine.exists(x => x > 0 && x < 100))
          assert(team.losses.exists(_.size == possession.turnovers))
          assert(squad.flatMap(_.keeperDistribution).size == 1)
          assert(squad.forall(p => p.keeperDistribution.forall(k => p.passing.exists(s =>
            s.attempts == k.attempts && s.completed == k.completed))))
          assert(team.highPress.isDefined && team.cornerSetups.isDefined)
          assert(field.touches == squad.flatMap(_.field).map(_.touches).sum)
          assert(field.fouls == squad.flatMap(_.field).map(_.fouls).sum)
          assert(field.boxShots <= field.locatedShots && field.locatedShots == squad.flatMap(_.recordedShots).sum)
          assert(p.defensive.attempts + p.middle.attempts + p.attacking.attempts == squad.flatMap(_.passing).map(_.attempts).sum)
          assert(p.progressive <= p.forward && p.forward <= p.located && p.located <= squad.flatMap(_.passing).map(_.completed).sum)
          assert(squad.forall(player => player.movement.exists(m => m.samples == player.heatmap.map(_.sum).sum &&
            m.running.exists(_.metres >= 0)) && player.finalFitness == history.frames.last.state.athletes
              .find(_.id == player.athleteId).map(_.condition.fitness)))
        }
        assert(analysis.forall(p => p.passLosses.isDefined && p.interceptions.isDefined))
        assert(analysis.flatMap(_.interceptions).sum <= analysis.flatMap(_.passLosses).sum)
        assert(analysis.flatMap(_.passLosses).sum <= report.possession.map(_.turnovers).sum)
        val seconds = allPlayback.map(frame => frame.clock.minute * 60 + frame.clock.second.getOrElse(0))
        assert(seconds == (0 to 5400 by 5).toVector)
        val samples = allPlayback.flatMap(_.players.map(_.athleteId)).groupMapReduce(identity)(_ => 1)(_ + _)
        assert(analysis.size == 23 && analysis.map(_.athleteId).toSet == samples.keySet)
        val byPlayer = analysis.map(player => player.athleteId -> player).toMap
        assert(byPlayer(homeRoster.head.id).playedSeconds == 5400)
        assert(byPlayer(homeRoster(10).id).playedSeconds == 2700 && byPlayer(substitute).playedSeconds == 2700)
        assert(analysis.forall(player => player.heatmap.size == 6 && player.heatmap.forall(_.size == 10) &&
          player.heatmap.map(_.sum).sum == samples(player.athleteId)))
        assert(!byPlayer.contains(awayOff) && byPlayer(awayBench).playedSeconds == 5400)
        val fitness = history.frames.last.state.athletes.map(a => a.id -> a.condition.fitness).toMap
        assert(fitness(awayOff) == 80 && fitness(awayBench) == 68 && fitness(substitute) == 87)
        result.state match
          case MatchState.Finished(score, Some(detail)) =>
            assert(detail.clock.minute == 90)
            assert(detail.frames.head.homePlan == 0 && detail.frames.last.homePlan == 2)
            assert(detail.plans(2).tactic == tactic)
            assert(detail.substitutionsHome == 1 && detail.substitutionsAway == 0)
            assert(detail.appearances == byPlayer.keySet)
            assert(detail.contactTrackingComplete.contains(true))
            assert(analysis.forall(p => p.keyPasses.isDefined && p.assists.isDefined &&
              p.assists.get <= p.keyPasses.get))
            assert(analysis.flatMap(_.assists).sum <= score.homeGoals + score.awayGoals)
            assert(laterPlayback.forall(_.players.exists(_.athleteId == substitute)))
            assert(detail.frames.map(_.clock.minute).distinct.size >= 90)
            assert(detail.frames.size < allPlayback.size)
            assert(detail.events.count(_.fact == HalfTime) == 1)
            assert(detail.events.last.fact == FullTime)
            assert(detail.shotTrackingComplete.contains(true), "Rebuild GRF with tools/build_grf_linux.sh to enable shot tracking")
            verifyPasses(detail, analysis)
            verifyScoring(detail, analysis, score)
            assert(table.find(_.teamId == home).exists(row => row.played == 1 && row.goalsFor == score.homeGoals))
          case _ => throw new AssertionError("Match did not finish with replay details")
        assert(history.frames.map(_.revision) == (0L to finished.revision).toVector)
        assert(history.frames.last.state.conversations == past.state.conversations)
        assert(history.frames.find(_.revision == firstSnapshot.revision).contains(firstSnapshot))
        verifyLegacyDetail(firstSnapshot)
      }
    yield ()

  private def verifyPasses(detail: DetailedMatch, analysis: Vector[MatchPlayerAnalysis]): Unit =
    assert(detail.events.exists(_.fact.isInstanceOf[Touch]))
    val passes = detail.events.collect { case Timed(_, pass: Pass, _) => pass }
    assert(passes.exists(_.intendedReceiver.isDefined))
    assert(analysis.forall(_.passing.isDefined))
    assert(analysis.flatMap(_.passing).map(_.attempts).sum == passes.size)
    analysis.foreach { player =>
      val stats = player.passing.get
      assert(stats.completed + stats.opponentControl + stats.returnedToPasser + stats.outOfPlay + stats.unresolved == stats.attempts)
      assert(stats.connections.map(_.count).sum == stats.completed)
      assert(stats.connections.forall(link => link.receiver != player.athleteId &&
        analysis.exists(p => p.athleteId == link.receiver && p.teamId == player.teamId)))
    }
    passes.foreach { pass =>
      assert(pass.touch.at.isDefined && pass.target.isEmpty)
      val team = analysis.find(_.athleteId == pass.touch.by).get.teamId
      assert(pass.intendedReceiver.forall(id => analysis.exists(p => p.athleteId == id && p.teamId == team)))
    }

  private def verifyScoring(detail: DetailedMatch, analysis: Vector[MatchPlayerAnalysis], score: MatchResult): Unit =
    val keyframes = detail.frames.map(frame => (frame.clock.minute, frame.clock.second) -> frame).toMap
    val shots = detail.events.collect { case Timed(clock, Shot(touch, target), step) =>
      val athlete = touch.by
      assert(touch.kind != TouchKind.Unknown && touch.at.isDefined && step.isDefined)
      val team = analysis.find(_.athleteId == athlete).get.teamId
      assert(target.isEmpty)
      val frame = keyframes((clock.minute, clock.second))
      val plan = detail.plans(if team == home then frame.homePlan else frame.awayPlan)
      assert(plan.teamId == team && plan.lineup.starters.exists(_.athleteId == athlete))
      (team, athlete)
    }
    assert(shots.nonEmpty)
    val shotsByPlayer = shots.groupMapReduce(identity)(_ => 1)(_ + _)
    val goals = detail.events.collect { case Timed(_, Goal(team, scorer), _) =>
      scorer.foreach {
        case GoalCredit.ScoredBy(id) => assert(analysis.exists(p => p.athleteId == id && p.teamId == team))
        case GoalCredit.OwnGoalBy(id) => assert(analysis.exists(p => p.athleteId == id && p.teamId != team))
      }
      team
    }
    assert(goals.count(_ == home) == score.homeGoals && goals.count(_ == away) == score.awayGoals)
    val credited = detail.events.collect { case Timed(_, Goal(_, Some(GoalCredit.ScoredBy(id))), _) => id }
    assert(analysis.forall(player => player.recordedGoals == credited.count(_ == player.athleteId) && player.recoveries.isDefined &&
      player.recordedShots.contains(shotsByPlayer.getOrElse((player.teamId, player.athleteId), 0))))
    val recoveries = detail.events.count(_.fact.isInstanceOf[Recovery])
    assert(analysis.flatMap(_.recoveries).sum == recoveries)

  private def verifyLegacyDetail(firstSnapshot: CareerSnapshot): Unit =
    val firstDetail = firstSnapshot.state.matches.find(_.id == fixture).get.state match
      case MatchState.Playing(detail) => detail
      case _ => throw new AssertionError("Expected an active match after the first segment")
    assert(firstDetail.simulation.contains(MatchSimulation.Grf))
    val oldClock = Json.obj("minute" -> Json.fromInt(14), "sequence" -> Json.fromInt(1))
    assert(oldClock.as[MatchClock] == Right(MatchClock(14, 1)))
    val oldField = Json.obj(
      "players" -> firstDetail.frames.last.players.asJson,
      "ball" -> Json.obj("Loose" -> Json.obj("at" -> firstDetail.frames.last.ball.asJson)),
      "lastPossession" -> home.asJson,
      "regainedAt" -> 14.asJson
    )
    val oldDetail = firstDetail.asJson.mapObject(_.remove("simulation").remove("shotTrackingComplete")
      .remove("contactTrackingComplete").add("field", oldField))
    assert(oldDetail.as[DetailedMatch] == Right(firstDetail.copy(simulation = None, shotTrackingComplete = None,
      contactTrackingComplete = None)))
    assert(!firstDetail.asJson.asObject.exists(_.contains("field")))
