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
      ok(ResolveRevisionMessage(world)).flatMap(at => ok(GetMatchMessage(at, fixture))).map(_.state match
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
      opened <- ok(StartMatchMessage(write(reached, "start"), fixture, a,
        b.copy(tacticId = TacticId("opening-away"))).forActor(actor))
      playing <- ok(AdvanceMatchMessage(write(opened, "play"), fixture, Some(20000)).forActor(actor))
      saved <- ok(SaveRegisteredTacticMessage(write(playing, "second"), actor, home, second))
      unchanged <- current
      _ <- IO(assert(unchanged.plans.head.tactic == first && unchanged.pending.isEmpty))
      draft <- ok(ChangeMatchPlanMessage(write(saved, "draft"), fixture, home, a.copy(tacticVersion = 2)).forActor(actor))
      stopped <- ok(AdvanceMatchMessage(write(draft, "pause"), fixture).forActor(actor))
      waiting <- current
      _ <- IO(assert(waiting.phase == ManagerPhase.FirstHalf && waiting.windowId.isDefined &&
        waiting.plans.size == 2 && waiting.pending.map(_.tactic) == Vector(second)))
      confirm = AdvanceMatchMessage(write(stopped, "confirm"), fixture,
        targetMs = Some(waiting.clock.matchTimeMs + 20000), confirmWindow = waiting.windowId, recordPlayback = Some(true))
      rollback <- db.runTransaction(c => confirm.forActor(actor).plan(c).map(_.flatMap(_ =>
        Left(CareerError.InvalidState("Injected rollback")): Either[CareerError, Unit])))
      restored <- current
      _ <- IO(assert(rollback == Left(CareerError.InvalidState("Injected rollback")) && restored == waiting))
      rolledBackFrames <- ok(GetMatchPlaybackMessage(world, fixture, stopped.revision, stopped.revision + 1))
      _ <- IO(assert(rolledBackFrames.isEmpty))
      confirmed <- ok(confirm.forActor(actor))
      again <- ok(confirm.forActor(actor))
      frames <- ok(GetMatchPlaybackMessage(world, fixture, stopped.revision, confirmed.revision))
      _ <- IO(assert(frames.head.clock.matchTimeMs == waiting.clock.matchTimeMs))
      applied <- current
      effective = applied.plans.last.effectiveAt
      _ <- IO {
        assert(confirmed == again && applied.pending.isEmpty && applied.substitutionsHome == 0)
        assert(applied.plans.last.tactic == second && effective == waiting.clock)
        assert(applied.clock.matchTimeMs > waiting.clock.matchTimeMs)
        assert(applied.events.count(_.fact.isInstanceOf[PlanApplied]) == 1)
        assert(!applied.events.exists(_.fact.isInstanceOf[Substitution]))
      }
      half <- ok(AdvanceMatchMessage(write(confirmed, "half"), fixture).forActor(actor))
      interval <- current
      done <- ok(AdvanceMatchMessage(write(half, "end"), fixture,
        confirmWindow = interval.windowId).forActor(actor))
      _ <- ok(SaveRegisteredTacticMessage(write(done, "third"), actor, home, third))
      full <- current
      latest <- ok(ResolveRevisionMessage(world))
      report <- ok(GetMatchReportMessage(latest, fixture))
      _ <- IO {
        assert(full.plans.filter(_.teamId == home).map(_.tactic) == Vector(first, second))
        assert(full.phase == ManagerPhase.FullTime && full.substitutionsHome == 0)
        assert(report.players.size == 22 && full.players.count(_.enteredMs.isDefined) == 22)
        println(s"GRF tactics confirmed at ${waiting.clock.matchTimeMs} ms, no substitutions, historical plans retained")
      }
    yield ()
  }
