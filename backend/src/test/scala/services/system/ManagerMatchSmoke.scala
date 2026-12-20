package services.system

import cats.effect.{IO, IOApp}
import scala.util.Using
import services.career.api.AdvanceWorldMessage
import services.career.objects.apiTypes.WorldUpdate
import services.matches.api.*
import services.matches.objects.*
import services.matches.objects.apiTypes.MatchReport
import SmokeData.*

/** Real subprocesses, separate DB transactions, no playback required. */
object ManagerMatchSmoke extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.use { database =>
    val routes = new SmokeRoutes(database)
    import routes.*

    def sql(command: String) = database.run(c => IO.blocking {
      Using.resource(c.createStatement())(_.executeUpdate(command))
    })
    def count(table: String) = database.run(c => IO.blocking {
      Using.resource(c.createStatement()) { statement =>
        Using.resource(statement.executeQuery("SELECT COUNT(*) FROM football_match_" + table)) { rows =>
          require(rows.next())
          rows.getInt(1)
        }
      }
    })
    def current = send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None)).map(_.state match
      case MatchState.Playing(detail) => detail
      case MatchState.Finished(_, Some(detail)) => detail
      case _ => throw new AssertionError("Expected a detailed match"))
    def advance(message: AdvanceMatchMessage) = send[AdvanceMatchMessage, WorldUpdate]("advancematch", message)
    val changedLineup = a.lineup.copy(starters = a.lineup.starters.updated(10, LineupAssignment("s10", substitute)),
      substitutes = Vector.empty)
    def draft(v: WorldUpdate, name: String, selection: MatchSelection) =
      send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan", ChangeMatchPlanMessage(write(v, name), fixture, home, selection))

    for
      scheduled <- CareerSmoke.prepare(routes)
      reached <- send[AdvanceWorldMessage, WorldUpdate]("advanceworld", AdvanceWorldMessage(write(scheduled, "kickoff"), kickoff))
      start <- send[StartMatchMessage, WorldUpdate]("startmatch", StartMatchMessage(write(reached, "start"), fixture, a, b, Some(true)))
      early <- advance(AdvanceMatchMessage(write(start, "check"), fixture, Some(10000)))
      atTen <- current
      _ <- IO(assert(atTen.manager.exists(m => m.phase == ManagerPhase.FirstHalf && m.windowId.isEmpty)))
      check <- advance(AdvanceMatchMessage(write(early, "same-minute"), fixture, Some(20000)))
      temporary <- draft(check, "preview", a.copy(lineup = changedLineup))
      cancelled <- draft(temporary, "cancel", a)
      noChange <- current
      _ <- IO(assert(noChange.manager.get.pending.isEmpty && noChange.substitutionsHome == 0))
      awayChange = b.lineup.copy(starters = b.lineup.starters.updated(10, LineupAssignment("s10", b.lineup.substitutes.head)),
        substitutes = Vector.empty)
      request <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
        ChangeMatchPlanMessage(write(cancelled, "away-request"), fixture, away, b.copy(lineup = awayChange)))
      stopped <- advance(AdvanceMatchMessage(write(request, "stop"), fixture))
      restart <- current
      _ <- IO {
        assert(restart.manager.get.phase == ManagerPhase.FirstHalf && restart.manager.get.windowId.nonEmpty)
        assert(restart.substitutionsAway == 0 && restart.manager.get.pending.size == 1)
      }
      first = AdvanceMatchMessage(write(stopped, "half"), fixture, confirmWindow = restart.manager.get.windowId)
      atHalf <- advance(first)
      duplicate <- advance(first)
      half <- current
      window = half.manager.get.windowId.get
      _ <- IO {
        assert(duplicate == atHalf && half.manager.get.phase == ManagerPhase.HalfTime)
        assert(half.events.last.fact == HalfTime && half.frames.isEmpty)
        assert(half.manager.get.players.size == 24 && half.substitutionsAway == 1)
        assert(half.plans.last.effectiveAt == restart.clock && half.plans.last.teamId == away)
      }
      _ <- reject("getmatchreport", GetMatchReportMessage(world, fixture), 409)
      pending <- draft(atHalf, "draft", a.copy(lineup = changedLineup))
      waiting <- current
      _ <- IO(assert(waiting.manager.get.pending.size == 1 && waiting.substitutionsHome == 0 && waiting.plans.size == 3))
      resume = AdvanceMatchMessage(write(pending, "resume"), fixture, Some(3000000), confirmWindow = Some(window))
      _ <- reject("advancematch", resume.copy(confirmWindow = Some(window + 1)), 400)
      resumed <- advance(resume)
      active <- current
      _ <- IO {
        assert(active.substitutionsHome == 1 && active.manager.get.pending.isEmpty)
        assert(active.manager.get.players.find(_.athleteId == substitute).exists(_.status == LineupStatus.OnField("s10")))
        assert(active.events.count(_.fact.isInstanceOf[Substitution]) == 2)
      }
      _ <- reject("changematchplan", ChangeMatchPlanMessage(write(resumed, "return"), fixture, home, a), 400)
      terminal = AdvanceMatchMessage(write(resumed, "finish"), fixture)
      _ <- sql("CREATE TRIGGER fail_report AFTER INSERT ON football_match_reports BEGIN SELECT RAISE(ABORT,'test rollback'); END")
      failure <- database.runTransaction(terminal.plan).attempt
      _ <- IO(assert(failure.left.exists(_.getMessage.contains("test rollback")), failure))
      unchanged <- current
      rolledBack <- count("reports")
      snapshots <- count("engine_state")
      _ <- IO(assert(unchanged == active && snapshots == 1 && rolledBack == 0))
      _ <- sql("DROP TRIGGER fail_report")
      result <- advance(terminal)
      again <- advance(terminal)
      full <- current
      reports <- count("reports")
      remaining <- count("engine_state")
      frames <- count("playback")
      chunks <- count("replay_chunks")
      _ <- IO {
        assert(result == again && reports == 1 && remaining == 0 && frames == 0 && chunks == 0)
        assert(full.events.last.fact == FullTime && full.manager.get.phase == ManagerPhase.FullTime)
        assert(full.appearances.contains(substitute))
      }
      _ <- sql("DROP TABLE football_match_playback")
      _ <- sql("DROP TABLE football_match_replay_chunks")
      withoutReplay <- current
      _ <- IO(assert(withoutReplay == full))
      report <- send[GetMatchReportMessage, MatchReport]("getmatchreport", GetMatchReportMessage(world, fixture))
      _ <- IO {
        assert(report.players.size == 24 && report.players.forall(p => p.recordedShots.isDefined && p.assists.isEmpty))
        assert(report.players.find(_.athleteId == substitute).exists(_.playedSeconds == 2700))
        assert(report.players.find(_.athleteId == homeRoster(10).id).exists(_.playedSeconds == 2700))
        assert(report.players.flatMap(_.recordedShots).sum == full.events.count(_.fact.isInstanceOf[Shot]))
        assert(report.teams.flatMap(_.goals) == Vector(full.score.homeGoals, full.score.awayGoals))
        assert(report.teams.flatMap(_.shots).sum == report.players.flatMap(_.recordedShots).sum)
        assert(report.teams.flatMap(_.halfTimeGoals) == Vector(half.score.homeGoals, half.score.awayGoals))
        println(s"Native report without replay: ${full.score}, ${report.players.size} appearances")
      }
      _ <- sql("DELETE FROM football_match_reports")
      _ <- reject("getmatchreport", GetMatchReportMessage(world, fixture), 409)
    yield ()
  }
