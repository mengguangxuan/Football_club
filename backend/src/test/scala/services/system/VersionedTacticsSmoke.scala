package services.system

import cats.effect.{IO, IOApp}
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.CareerError
import services.career.objects.apiTypes.WorldWrite
import services.matches.api.*
import services.matches.objects.*
import services.system.api.APIMessage
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage}
import SmokeData.*

/** A saved version becomes effective only after GRF acknowledges the pending window. */
object VersionedTacticsSmoke extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.empty { db =>
    def ok[A](command: APIMessage[Either[CareerError, A]]): IO[A] =
      db.runTransaction(command.plan).map(_.fold(e => throw new AssertionError(e), identity))
    def current: IO[DetailedMatch] =
      ok(ResolveRevisionMessage(world)).flatMap(at => ok(GetRegisteredMatchMessage(at, fixture))).map(_.state match
        case MatchState.Playing(detail) => detail
        case MatchState.Finished(_, Some(detail)) => detail
        case other => throw new AssertionError(other))
    val actor = world.value
    for
      _ <- db.initialize(VersionedStore.initialize)
      created <- ok(CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), actor, SeasonData.opening))
      base <- ok(ResolveRevisionMessage(world))
      default <- ok(GetTacticMessage(base, home, TacticId("opening-home"), 1))
      first = default.copy(id = tacticId, instructions = TeamInstructions(.62, .43))
      second = first.copy(version = 2, instructions = first.instructions.copy(defenseWidth = .85))
      third = second.copy(version = 3, instructions = second.instructions.copy(offenseDepth = .56))
      ready <- ok(SaveRegisteredTacticMessage(write(created, "first"), actor, home, first))
      reached <- ok(AdvanceWorldMessage(write(ready, "kickoff"), actor, kickoff))
      opened <- ok(StartRegisteredMatchMessage(write(reached, "start"), actor, fixture, a,
        b.copy(tacticId = TacticId("opening-away"))))
      playing <- ok(AdvanceRegisteredMatchMessage(write(opened, "play"), actor, fixture, 20000))
      saved <- ok(SaveRegisteredTacticMessage(write(playing, "second"), actor, home, second))
      unchanged <- current
      _ <- IO(assert(unchanged.plans.head.tactic == first && unchanged.manager.get.pending.isEmpty))
      draft <- ok(ChangeRegisteredMatchPlanMessage(write(saved, "draft"), actor, fixture, home, a.copy(tacticVersion = 2)))
      stopped <- ok(AdvanceRegisteredMatchMessage(write(draft, "pause"), actor, fixture))
      waiting <- current
      window = waiting.manager.get
      _ <- IO(assert(window.phase == ManagerPhase.FirstHalf && window.windowId.isDefined &&
        waiting.plans.size == 2 && window.pending.map(_.tactic) == Vector(second)))
      confirm = AdvanceRegisteredMatchMessage(write(stopped, "confirm"), actor, fixture,
        targetMs = window.matchTimeMs + 20000, confirmWindow = window.windowId)
      rollback <- db.runTransaction(c => confirm.plan(c).map(_.flatMap(_ =>
        Left(CareerError.InvalidState("Injected rollback")): Either[CareerError, Unit])))
      restored <- current
      _ <- IO(assert(rollback == Left(CareerError.InvalidState("Injected rollback")) && restored == waiting))
      confirmed <- ok(confirm)
      again <- ok(confirm)
      applied <- current
      effective = applied.plans.last.effectiveAt
      _ <- IO {
        assert(confirmed == again && applied.manager.get.pending.isEmpty && applied.substitutionsHome == 0)
        assert(applied.plans.last.tactic == second && effective == waiting.clock)
        assert(effective.minute * 60000 + effective.second.get * 1000 + effective.millisecond.get == window.matchTimeMs)
        assert(applied.manager.get.matchTimeMs > window.matchTimeMs)
        assert(applied.events.count(_.fact.isInstanceOf[PlanApplied]) == 1)
        assert(!applied.events.exists(_.fact.isInstanceOf[Substitution]))
      }
      half <- ok(AdvanceRegisteredMatchMessage(write(confirmed, "half"), actor, fixture))
      interval <- current
      done <- ok(AdvanceRegisteredMatchMessage(write(half, "end"), actor, fixture,
        confirmWindow = interval.manager.get.windowId))
      _ <- ok(SaveRegisteredTacticMessage(write(done, "third"), actor, home, third))
      full <- current
      latest <- ok(ResolveRevisionMessage(world))
      report <- ok(GetRegisteredMatchReportMessage(latest, fixture))
      _ <- IO {
        assert(full.plans.filter(_.teamId == home).map(_.tactic) == Vector(first, second))
        assert(full.manager.get.phase == ManagerPhase.FullTime && full.substitutionsHome == 0)
        assert(report.players.size == 22 && full.manager.get.players.count(_.enteredMs.isDefined) == 22)
        println(s"GRF tactics confirmed at ${window.matchTimeMs} ms, no substitutions, historical plans retained")
      }
    yield ()
  }
