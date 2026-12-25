package services.system

import services.tactics.api.SaveTacticMessage
import services.tactics.objects.TacticId
import cats.effect.{IO, IOApp}
import scala.util.Using
import services.career.objects.apiTypes.WorldUpdate
import services.matches.api.*
import services.matches.objects.*
import services.matches.objects.apiTypes.MatchReport
import SmokeData.*
import services.timeline.api.AdvanceWorldMessage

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
    val changedLineup = a.lineup.copy(starters = a.lineup.starters.updated(10, LineupAssignment(slots(10).id, substitute)),
      substitutes = Vector.empty)
    def draft(v: WorldUpdate, name: String, selection: MatchSelection) =
      send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan", ChangeMatchPlanMessage(write(v, name), world.value, fixture, home, selection))

    def firstHalf = for
      scheduled <- CareerSmoke.prepare(routes)
      reached <- send[AdvanceWorldMessage, WorldUpdate]("advanceworld", AdvanceWorldMessage(write(scheduled, "kickoff"), world.value, kickoff))
      start <- send[StartMatchMessage, WorldUpdate]("startmatch", StartMatchMessage(write(reached, "start"), world.value, fixture, a, b.copy(tacticId = TacticId("opening-away"))))
      early <- advance(AdvanceMatchMessage(write(start, "check"), world.value, fixture, Some(10000)))
      atTen <- current
      _ <- IO(assert(atTen.phase == ManagerPhase.FirstHalf && atTen.windowId.isEmpty))
      check <- advance(AdvanceMatchMessage(write(early, "same-minute"), world.value, fixture, Some(20000)))
      temporary <- draft(check, "preview", a.copy(lineup = changedLineup))
      cancelled <- draft(temporary, "cancel", a)
      noChange <- current
      _ <- IO(assert(noChange.pending.isEmpty && noChange.substitutions(home) == 0))
      _ <- reject("changematchplan", ChangeMatchPlanMessage(write(cancelled, "away-request"), world.value, fixture, away, b), 409)
      revised <- send[SaveTacticMessage, WorldUpdate]("savetactic",
        SaveTacticMessage(write(cancelled, "adjust"), world.value, home, SmokeData.proposalFor(CoachPlanFixture.revised)))
      request <- draft(revised, "home-request", a.copy(tacticVersion = 2))
      stopped <- advance(AdvanceMatchMessage(write(request, "stop"), world.value, fixture))
      restart <- current
      _ <- IO {
        assert(restart.phase == ManagerPhase.FirstHalf && restart.windowId.nonEmpty)
        assert(restart.restart.nonEmpty)
        assert(restart.currentPlan(home).exists(_.tactic.entries.isEmpty))
        assert(restart.pending.exists(_.tactic == CoachPlanFixture.revised))
        assert(restart.substitutions(away) == 0 && restart.pending.size == 1)
      }
      first = AdvanceMatchMessage(write(stopped, "half"), world.value, fixture, confirmWindow = restart.windowId)
      atHalf <- advance(first)
      duplicate <- advance(first)
      half <- current
      _ <- IO {
        assert(duplicate == atHalf && half.phase == ManagerPhase.HalfTime)
        assert(half.events.last.fact == HalfTime)
        assert(half.currentPlan(home).exists(_.tactic == CoachPlanFixture.revised))
        assert(half.playerStates.size == 24 && half.substitutions(away) == 0)
        assert(half.events.exists {
          case Timed(clock, plan: MatchPlan) => clock.matchTimeMs == restart.clock.matchTimeMs && plan.teamId == home
          case _ => false
        })
      }
      _ <- reject("getmatchreport", GetMatchReportMessage(world, fixture), 409)
    yield (atHalf, half)

    for
      interval <- firstHalf
      (atHalf, half) = interval
      window = half.windowId.get
      pending <- draft(atHalf, "draft", a.copy(lineup = changedLineup))
      waiting <- current
      _ <- IO(assert(waiting.pending.size == 1 && waiting.substitutions(home) == 0 && waiting.events.count(_.fact.isInstanceOf[MatchPlan]) == 1))
      resume = AdvanceMatchMessage(write(pending, "resume"), world.value, fixture, Some(3000000), confirmWindow = Some(window))
      _ <- reject("advancematch", resume.copy(confirmWindow = Some(window + 1)), 400)
      resumed <- advance(resume)
      active <- current
      _ <- IO {
        assert(active.restart.isEmpty)
        assert(active.currentPlan(home).exists(_.tactic.entries.isEmpty))
        assert(active.substitutions(home) == 1 && active.pending.isEmpty)
        assert(active.playerStates.find(_.athleteId == substitute).exists(_.status == LineupStatus.OnField(slots(10).id)))
        assert(active.events.count(_.fact.isInstanceOf[Substitution]) == 1)
      }
      _ <- reject("changematchplan", ChangeMatchPlanMessage(write(resumed, "return"), world.value, fixture, home, a), 400)
      terminal = AdvanceMatchMessage(write(resumed, "finish"), world.value, fixture)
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
      frames <- count("coordinates")
      _ <- IO {
        assert(result == again && reports == 1 && remaining == 0 && frames == 0)
        assert(full.events.last.fact == FullTime && full.phase == ManagerPhase.FullTime)
        assert(full.appearances.exists(_.athleteId == substitute))
      }
      _ <- sql("DROP TABLE football_match_coordinates")
      withoutReplay <- current
      _ <- IO(assert(withoutReplay == full))
      report <- send[GetMatchReportMessage, MatchReport]("getmatchreport", GetMatchReportMessage(world, fixture))
      _ <- IO {
        val playedMs = MatchReportSmoke.durations(report)
        assert(playedMs.size == 23 && playedMs(substitute) == 2700000 && playedMs(homeRoster(10).id) == 2700000)
        assert(full.events.map(_.clock.sequence) == (1 to full.events.size).toVector)
        assert(report.score == full.score)
        assert(report.halfTime == half.score)
        println(s"Native report without replay: ${full.score}, ${playedMs.size} appearances")
      }
      _ <- sql("DELETE FROM football_match_reports")
      _ <- reject("getmatchreport", GetMatchReportMessage(world, fixture), 409)
    yield ()
  }
