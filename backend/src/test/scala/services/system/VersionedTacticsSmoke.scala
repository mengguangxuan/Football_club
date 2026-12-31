package services.system

import services.tactics.api.{GetTacticMessage, SaveTacticMessage}
import services.tactics.objects.{TacticId, TeamInstructions}
import cats.effect.{IO, IOApp}
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.CareerError
import services.career.objects.apiTypes.WorldWrite
import services.matches.api.*
import services.matches.objects.*
import services.matches.objects.apiTypes.{PlanInterval, PlanUsage, TacticVersionRef}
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
    val v1 = TacticVersionRef(tacticId, 1)
    val v2 = TacticVersionRef(tacticId, 2)
    val v3 = TacticVersionRef(tacticId, 3)
    def uses(revision: Long, versions: TacticVersionRef*) =
      ok(ResolveRevisionMessage(world, Some(revision))).flatMap(at =>
        ok(FindMatchPlanUsesMessage(at, home, versions.toSet))).map(_.map(_.usage))
    for
      _ <- db.initialize(VersionedStore.initialize)
      created <- ok(CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), actor, SeasonData.opening))
      base <- ok(ResolveRevisionMessage(world))
      default <- ok(GetTacticMessage(base, home, TacticId("opening-home"), 1))
      first = default.copy(id = tacticId, instructions = TeamInstructions(.62, .43))
      second = first.copy(version = 2, instructions = first.instructions.copy(
        offenseWidth = .85, defenseDepth = .62, offenseOwnHalf = .4, defenseOwnHalf = .65,
        offenseMidfieldFocus = .76, defenseMidfieldFocus = .46,
        offenseMidfieldFocusStrength = .59, defenseMidfieldFocusStrength = .78,
        offenseSideFocusStrength = .26, defenseSideFocusStrength = .22,
        offenseMicroFocusStrength = .67, defenseMicroFocusStrength = .71,
        dribbleCenterMagnet = .61, dribbleOffensiveness = .82))
      third = second.copy(version = 3, instructions = second.instructions.copy(offenseDepth = .56))
      ready <- ok(SaveTacticMessage(write(created, "first"), actor, home, SmokeData.proposalFor(first)))
      reached <- ok(AdvanceWorldMessage(write(ready, "kickoff"), actor, kickoff))
      opened <- ok(StartMatchMessage(write(reached, "start"), world.value, fixture, a,
        b.copy(tacticId = TacticId("opening-away"))))
      playing <- ok(AdvanceMatchMessage(write(opened, "play"), world.value, fixture, Some(20000)))
      saved <- ok(SaveTacticMessage(write(playing, "second"), actor, home, SmokeData.proposalFor(second)))
      unchanged <- current
      _ <- IO(assert(unchanged.currentPlan(home).exists(_.tactic == first) && unchanged.pending.isEmpty))
      draft <- ok(ChangeMatchPlanMessage(write(saved, "draft"), world.value, fixture, home, a.copy(tacticVersion = 2)))
      stopped <- ok(AdvanceMatchMessage(write(draft, "pause"), world.value, fixture))
      waiting <- current
      _ <- IO(assert(waiting.phase == ManagerPhase.FirstHalf && waiting.windowId.isDefined &&
        waiting.currentPlan(home).exists(_.tactic == first) && waiting.pending.map(_.tactic) == Vector(second)))
      confirm = AdvanceMatchMessage(write(stopped, "confirm"), world.value, fixture,
        targetMs = Some(waiting.clock.matchTimeMs + 20000), confirmWindow = waiting.windowId, recordPlayback = Some(true))
      rollback <- db.runTransaction(c => confirm.plan(c).map(_.flatMap(_ =>
        Left(CareerError.InvalidState("Injected rollback")): Either[CareerError, Unit])))
      restored <- current
      _ <- IO(assert(rollback == Left(CareerError.InvalidState("Injected rollback")) && restored == waiting))
      rolledBackFrames <- ok(GetMatchPlaybackMessage(world, fixture, stopped.revision, stopped.revision + 1))
      _ <- IO(assert(rolledBackFrames.isEmpty))
      confirmed <- ok(confirm)
      again <- ok(confirm)
      frames <- ok(GetMatchPlaybackMessage(world, fixture, stopped.revision, confirmed.revision))
      _ <- IO(assert(frames.head.clock.matchTimeMs == waiting.clock.matchTimeMs))
      applied <- current
      effective = applied.events.collectFirst { case Timed(clock, _: MatchPlan) => clock }.get
      _ <- IO {
        assert(confirmed == again && applied.pending.isEmpty && applied.substitutions(home) == 0)
        assert(applied.currentPlan(home).exists(_.tactic == second) && effective == waiting.clock.copy(sequence = waiting.clock.sequence + 1))
        assert(applied.clock.matchTimeMs > waiting.clock.matchTimeMs)
        assert(applied.events.count(_.fact.isInstanceOf[MatchPlan]) == 1)
        assert(!applied.events.exists(_.fact.isInstanceOf[Substitution]))
      }
      half <- ok(AdvanceMatchMessage(write(confirmed, "half"), world.value, fixture))
      interval <- current
      done <- ok(AdvanceMatchMessage(write(half, "end"), world.value, fixture,
        confirmWindow = interval.windowId))
      _ <- ok(SaveTacticMessage(write(done, "third"), actor, home, SmokeData.proposalFor(third)))
      full <- current
      latest <- ok(ResolveRevisionMessage(world))
      report <- ok(GetMatchReportMessage(latest, fixture))
      registered <- uses(opened.revision, v1, v2)
      savedOnly <- uses(saved.revision, v2)
      pending <- uses(stopped.revision, v2)
      live <- uses(confirmed.revision, v1, v2)
      finished <- uses(latest.revision, v1, v2, v3)
      unused <- uses(latest.revision, v3)
      _ <- IO {
        val firstPeriod = PlanInterval(v1, MatchClock(0, 0), effective, active = false)
        assert(registered == Vector(PlanUsage.Registered(v1)) && savedOnly.isEmpty && unused.isEmpty)
        assert(pending == Vector(PlanUsage.Played(waiting.phase, Vector.empty, Some(v2))))
        assert(live == Vector(PlanUsage.Played(applied.phase,
          Vector(firstPeriod, PlanInterval(v2, effective, applied.clock, active = true)), None)))
        assert(finished == Vector(PlanUsage.Played(full.phase,
          Vector(firstPeriod, PlanInterval(v2, effective, full.clock, active = false)), None)))
        assert(full.openingPlans.exists(p => p.teamId == home && p.tactic == first) && full.currentPlan(home).exists(_.tactic == second))
        assert(full.phase == ManagerPhase.FullTime && full.substitutions(home) == 0)
        assert(MatchReportSmoke.durations(report).size == 22 && full.playerStates.count(_.enteredMs.isDefined) == 22)
        println(s"GRF tactics confirmed at ${waiting.clock.matchTimeMs} ms, no substitutions, historical plans retained")
      }
    yield ()
  }
