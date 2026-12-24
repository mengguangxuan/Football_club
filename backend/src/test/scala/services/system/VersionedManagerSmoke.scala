package services.system

import services.tactics.objects.TacticId
import cats.effect.{IO, IOApp}
import services.athlete.api.GetAthletesMessage
import services.athlete.objects.AthleteId
import services.squad.objects.SquadMembership
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.competition.api.GetStandingsMessage
import services.matches.api.*
import services.matches.objects.*
import services.squad.api.{AppointCoachMessage, TransferAthleteMessage}
import services.squad.objects.CoachControl
import services.system.api.APIMessage
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage}
import SmokeData.*

/** Real GRF, one connection per operation, versioned coordinates without world snapshots. */
object VersionedManagerSmoke extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.empty { db =>
    def ok[A](command: APIMessage[Either[CareerError, A]]): IO[A] =
      db.runTransaction(command.plan).map(_.fold(e => throw new AssertionError(e), identity))
    def reject[A](command: APIMessage[Either[CareerError, A]]): IO[Unit] =
      db.runTransaction(command.plan).map(result => assert(result.isLeft, result))
    def read = ok(ResolveRevisionMessage(world))
    val actor = world.value
    val extra = homeRoster.last.copy(id = AthleteId("extra"))
    val squad = SeasonData.opening.setup
    val opening = SeasonData.opening.copy(setup = squad.copy(athletes = squad.athletes :+ extra,
      squads = squad.squads :+ SquadMembership(extra.id, home, SmokeData.start, None)))
    val registered = athletes :+ extra
    val initial = a.copy(tacticId = TacticId("opening-home"), lineup = a.lineup.copy(
      starters = a.lineup.starters.reverse, substitutes = Vector(substitute, extra.id)))
    val opponent = b.copy(tacticId = TacticId("opening-away"))
    val change = initial.copy(lineup = a.lineup.copy(
      starters = a.lineup.starters.updated(10, LineupAssignment(slots(10).id, substitute)), substitutes = Vector.empty))
    val first = initial.copy(lineup = a.lineup.copy(
      starters = a.lineup.starters.updated(9, LineupAssignment(slots(9).id, extra.id))))
    val second = change.copy(lineup = change.lineup.copy(
      starters = change.lineup.starters.updated(9, LineupAssignment(slots(9).id, extra.id))))
    def draft(v: WorldUpdate, name: String, selection: MatchSelection) =
      ChangeMatchPlanMessage(write(v, name), world.value, fixture, home, selection)
    def prepare = for
      _ <- db.initialize(VersionedStore.initialize)
      created <- ok(CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), actor, opening))
      early = StartMatchMessage(write(created, "early"), world.value, fixture, initial, opponent)
      _ <- reject(early)
      reached <- ok(AdvanceWorldMessage(write(created, "kickoff"), actor, kickoff))
      start = early.copy(write = write(reached, "start"))
      _ <- reject(start.copy(actor = "other"))
      _ <- reject(start.copy(home = initial.copy(tacticId = opponent.tacticId)))
      _ <- reject(start.copy(home = initial.copy(lineup = initial.lineup.copy(substitutes = Vector(awayBench)))))
      opened <- ok(start)
      retry <- ok(start)
      base <- read
      _ <- IO(assert(retry == opened && opened.events == Vector(CareerEvent.MatchStarted(fixture))))
      _ <- reject(TransferAthleteMessage(write(opened, "move"), actor, substitute, away))
      _ <- reject(AppointCoachMessage(write(opened, "coach"), actor, home, coach, CoachControl.Computer))
      _ <- reject(AdvanceWorldMessage(write(opened, "skip"), actor, kickoff.plusSeconds(1)))
      _ <- reject(draft(opened, "other-side", opponent).copy(teamId = away))
      corrected <- ok(draft(opened, "correct", change))
      restored <- ok(draft(corrected, "restore", initial))
    yield (base, restored)

    def playback(restored: WorldUpdate) =
      val firstAdvance = AdvanceMatchMessage(write(restored, "ten"), world.value, fixture, Some(10000), recordPlayback = Some(true))
      for
        // Advance once without sampling, roll back, then repeat the same segment with sampling.
        withoutSampling <- db.runTransaction[Match, Unit] { c =>
          firstAdvance.copy(recordPlayback = Some(false)).plan(c).flatMap { result =>
            require(result.isRight)
            ResolveRevisionMessage(world).plan(c).flatMap { revision =>
              GetMatchMessage(revision.toOption.get, fixture).plan(c).map(game => Left(game.toOption.get))
            }
          }
        }
        ten <- ok(firstAdvance)
        atTen <- read
        sampled <- ok(GetMatchMessage(atTen, fixture))
        _ <- IO(assert(withoutSampling == Left(sampled)))
        tenAgain <- ok(firstAdvance)
        _ <- reject(firstAdvance.copy(recordPlayback = Some(false)))
        twenty <- ok(AdvanceMatchMessage(write(ten, "twenty"), world.value, fixture, Some(20000), recordPlayback = Some(true)))
        firstFrames <- ok(GetMatchPlaybackMessage(world, fixture, restored.revision, ten.revision))
        laterFrames <- ok(GetMatchPlaybackMessage(world, fixture, ten.revision, twenty.revision))
        allFrames <- ok(GetMatchPlaybackMessage(world, fixture, restored.revision, twenty.revision))
        otherFrames <- ok(GetMatchPlaybackMessage(world, MatchId("other"), restored.revision, twenty.revision))
        _ <- reject(GetMatchPlaybackMessage(world, fixture, twenty.revision, ten.revision))
        _ <- IO {
          assert(ten == tenAgain && firstFrames.nonEmpty && laterFrames.nonEmpty && otherFrames.isEmpty)
          assert(firstFrames.head.clock.matchTimeMs == 0 && firstFrames.last.clock.matchTimeMs < laterFrames.head.clock.matchTimeMs)
          assert(firstFrames ++ laterFrames == allFrames && allFrames.map(_.ball).distinct.size > 1)
          assert(allFrames.forall(f => f.players.size == 22 && f.ballHeight.isDefined &&
            f.players.map(_.athleteId).toSet == (initial.lineup.starters ++ opponent.lineup.starters).map(_.athleteId).toSet))
        }
      yield twenty

    for
      setup <- prepare
      (base, restored) = setup
      twenty <- playback(restored)
      preview <- ok(draft(twenty, "preview", change))
      cancelled <- ok(draft(preview, "cancel", initial))
      requested <- ok(draft(cancelled, "request", first))
      stopped <- ok(AdvanceMatchMessage(write(requested, "stop"), world.value, fixture))
      stoppedAt <- read
      restart <- ok(GetMatchMessage(stoppedAt, fixture))
      waiting = restart.state.asInstanceOf[MatchState.Playing].detail
      _ <- IO(assert(waiting.phase == ManagerPhase.FirstHalf && waiting.substitutions(home) == 0 &&
        waiting.pending.size == 1 && waiting.windowId.isDefined))
      half <- ok(AdvanceMatchMessage(write(stopped, "half"), world.value, fixture, confirmWindow = waiting.windowId))
      halfAt <- read
      paused <- ok(GetMatchMessage(halfAt, fixture))
      detail = paused.state.asInstanceOf[MatchState.Playing].detail
      window = detail.windowId.get
      _ <- IO(assert(detail.phase == ManagerPhase.HalfTime && detail.pending.isEmpty && detail.substitutions(home) == 1))
      _ <- reject(draft(half, "reentry", initial))
      pending <- ok(draft(half, "replace", second))
      finish = AdvanceMatchMessage(write(pending, "finish"), world.value, fixture, confirmWindow = Some(window))
      _ <- reject(finish.copy(confirmWindow = Some(window + 1)))
      failed <- db.runTransaction(c => finish.plan(c).map(_.flatMap { _ =>
        Left(CareerError.InvalidState("Injected failure after settlement")): Either[CareerError, Unit]
      }))
      before <- read
      _ <- IO(assert(failed.left.exists(_ == CareerError.InvalidState("Injected failure after settlement")) &&
        before.revision == pending.revision, failed))
      _ <- reject(GetMatchReportMessage(before, fixture))
      saved <- ok(finish)
      again <- ok(finish)
      _ <- reject(finish.copy(write = write(saved, "again")))
      current <- read
      game <- ok(GetMatchMessage(current, fixture))
      full = game.state.asInstanceOf[MatchState.Finished].detail.get
      players = full.playerStates
      report <- ok(GetMatchReportMessage(current, fixture))
      _ <- reject(GetMatchReportMessage(halfAt, fixture))
      original <- ok(GetMatchMessage(base, fixture))
      past <- ok(GetAthletesMessage(before, registered.map(_.id).toSet))
      now <- ok(GetAthletesMessage(current, registered.map(_.id).toSet))
      standings <- ok(GetStandingsMessage(current, season))
      _ <- IO {
        assert(saved == again && saved.events == Vector(CareerEvent.MatchFinished(fixture)))
        assert(original.state.asInstanceOf[MatchState.Playing].detail.phase == ManagerPhase.PreMatch)
        assert(full.participants.toSet == registered.toSet && past.toSet == registered.toSet)
        assert(full.substitutions(home) == 2 && full.events.count(_.fact.isInstanceOf[MatchPlan]) == 2)
        assert(players.find(_.athleteId == extra.id).exists(p => p.enteredMs.contains(waiting.clock.matchTimeMs)
          && p.durationAt(5400000).contains(5400000 - waiting.clock.matchTimeMs) && p.fitness.isFinite && p.cards >= 0))
        assert(players.find(_.athleteId == substitute).exists(p => p.enteredMs.contains(2700000) && p.durationAt(5400000).contains(2700000)))
        assert(players.find(_.athleteId == homeRoster(10).id).exists(_.leftMs.contains(2700000)))
        assert(players.find(_.athleteId == awayBench).exists(_.enteredMs.isEmpty))
        assert(full.appearances.size == 24 && MatchReportSmoke.durations(report).size == 24)
        assert(report.score == full.score && report.revision == current.revision)
        assert(standings.count(_.played == 38) == 2)
        now.foreach { player =>
          val cost = if player.id == awayBench then 0 else if player.id == substitute || player.id == extra.id then 7 else 12
          assert(player.condition.fitness == registered.find(_.id == player.id).get.condition.fitness - cost)
        }
        println(s"Versioned GRF verified: ${full.score}, ${MatchReportSmoke.durations(report).size} appearances, rollback and retry")
      }
      _ <- ok(TransferAthleteMessage(write(saved, "after"), actor, substitute, away))
    yield ()
  }
