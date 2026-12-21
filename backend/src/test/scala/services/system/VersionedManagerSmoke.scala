package services.system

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
import services.squad.api.{AppointRegisteredCoachMessage, TransferRegisteredAthleteMessage}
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
      starters = a.lineup.starters.updated(10, LineupAssignment("s10", substitute)), substitutes = Vector.empty))
    val first = initial.copy(lineup = a.lineup.copy(
      starters = a.lineup.starters.updated(9, LineupAssignment("s9", extra.id))))
    val second = change.copy(lineup = change.lineup.copy(
      starters = change.lineup.starters.updated(9, LineupAssignment("s9", extra.id))))
    def draft(v: WorldUpdate, name: String, selection: MatchSelection) =
      ChangeMatchPlanMessage(write(v, name), fixture, home, selection)
    for
      _ <- db.initialize(VersionedStore.initialize)
      created <- ok(CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), actor, opening))
      early = StartMatchMessage(write(created, "early"), fixture, initial, opponent)
      _ <- reject(early.forActor(actor))
      reached <- ok(AdvanceWorldMessage(write(created, "kickoff"), actor, kickoff))
      start = early.copy(write = write(reached, "start"))
      _ <- reject(start.forActor("other"))
      _ <- reject(start.copy(home = initial.copy(tacticId = opponent.tacticId)).forActor(actor))
      _ <- reject(start.copy(home = initial.copy(lineup = initial.lineup.copy(substitutes = Vector(awayBench)))).forActor(actor))
      opened <- ok(start.forActor(actor))
      retry <- ok(start.forActor(actor))
      base <- read
      _ <- IO(assert(retry == opened && opened.events == Vector(CareerEvent.MatchStarted(fixture))))
      _ <- reject(TransferRegisteredAthleteMessage(write(opened, "move"), actor, substitute, away))
      _ <- reject(AppointRegisteredCoachMessage(write(opened, "coach"), actor, home, coach, CoachControl.Computer))
      _ <- reject(AdvanceWorldMessage(write(opened, "skip"), actor, kickoff.plusSeconds(1)))
      _ <- reject(draft(opened, "other-side", opponent).copy(teamId = away).forActor(actor))
      corrected <- ok(draft(opened, "correct", change).forActor(actor))
      restored <- ok(draft(corrected, "restore", initial).forActor(actor))
      firstAdvance = AdvanceMatchMessage(write(restored, "ten"), fixture, Some(10000), recordPlayback = Some(true))
      // Advance once without sampling, roll back, then repeat the same segment with sampling.
      withoutSampling <- db.runTransaction[Match, Unit] { c =>
        firstAdvance.copy(recordPlayback = Some(false)).forActor(actor).plan(c).flatMap { result =>
          require(result.isRight)
          ResolveRevisionMessage(world).plan(c).flatMap { revision =>
            GetMatchMessage(revision.toOption.get, fixture).plan(c).map(game => Left(game.toOption.get))
          }
        }
      }
      ten <- ok(firstAdvance.forActor(actor))
      atTen <- read
      sampled <- ok(GetMatchMessage(atTen, fixture))
      _ <- IO(assert(withoutSampling == Left(sampled)))
      tenAgain <- ok(firstAdvance.forActor(actor))
      _ <- reject(firstAdvance.copy(recordPlayback = Some(false)).forActor(actor))
      twenty <- ok(AdvanceMatchMessage(write(ten, "twenty"), fixture, Some(20000), recordPlayback = Some(true)).forActor(actor))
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
      preview <- ok(draft(twenty, "preview", change).forActor(actor))
      cancelled <- ok(draft(preview, "cancel", initial).forActor(actor))
      requested <- ok(draft(cancelled, "request", first).forActor(actor))
      stopped <- ok(AdvanceMatchMessage(write(requested, "stop"), fixture).forActor(actor))
      stoppedAt <- read
      restart <- ok(GetMatchMessage(stoppedAt, fixture))
      waiting = restart.state.asInstanceOf[MatchState.Playing].detail
      _ <- IO(assert(waiting.phase == ManagerPhase.FirstHalf && waiting.substitutionsHome == 0 &&
        waiting.pending.size == 1 && waiting.windowId.isDefined))
      half <- ok(AdvanceMatchMessage(write(stopped, "half"), fixture, confirmWindow = waiting.windowId).forActor(actor))
      halfAt <- read
      paused <- ok(GetMatchMessage(halfAt, fixture))
      detail = paused.state.asInstanceOf[MatchState.Playing].detail
      window = detail.windowId.get
      _ <- IO(assert(detail.phase == ManagerPhase.HalfTime && detail.pending.isEmpty && detail.substitutionsHome == 1))
      _ <- reject(draft(half, "reentry", initial).forActor(actor))
      pending <- ok(draft(half, "replace", second).forActor(actor))
      finish = AdvanceMatchMessage(write(pending, "finish"), fixture, confirmWindow = Some(window))
      _ <- reject(finish.copy(confirmWindow = Some(window + 1)).forActor(actor))
      failed <- db.runTransaction(c => finish.forActor(actor).plan(c).map(_.flatMap { _ =>
        Left(CareerError.InvalidState("Injected failure after settlement")): Either[CareerError, Unit]
      }))
      before <- read
      _ <- IO(assert(failed.left.exists(_ == CareerError.InvalidState("Injected failure after settlement")) &&
        before.revision == pending.revision, failed))
      _ <- reject(GetMatchReportMessage(before, fixture))
      saved <- ok(finish.forActor(actor))
      again <- ok(finish.forActor(actor))
      _ <- reject(finish.copy(write = write(saved, "again")).forActor(actor))
      current <- read
      game <- ok(GetMatchMessage(current, fixture))
      full = game.state.asInstanceOf[MatchState.Finished].detail.get
      players = full.players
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
        assert(full.substitutionsHome == 2 && full.plans.size == 4)
        assert(players.find(_.athleteId == extra.id).exists(p => p.enteredMs.contains(waiting.clock.matchTimeMs)
          && p.playedMs == 5400000 - waiting.clock.matchTimeMs && p.fitness.isDefined && p.cards.isDefined))
        assert(players.find(_.athleteId == substitute).exists(p => p.enteredMs.contains(2700000) && p.playedMs == 2700000))
        assert(players.find(_.athleteId == homeRoster(10).id).exists(_.leftMs.contains(2700000)))
        assert(players.find(_.athleteId == awayBench).exists(_.enteredMs.isEmpty))
        assert(full.appearances.size == 24 && report.players.size == 24)
        assert(report.score == full.score && report.revision == current.revision)
        assert(standings.count(_.played == 38) == 2)
        now.foreach { player =>
          val cost = if player.id == awayBench then 0 else if player.id == substitute || player.id == extra.id then 7 else 12
          assert(player.condition.fitness == registered.find(_.id == player.id).get.condition.fitness - cost)
        }
        println(s"Versioned GRF verified: ${full.score}, ${report.players.size} appearances, rollback and retry")
      }
      _ <- ok(TransferRegisteredAthleteMessage(write(saved, "after"), actor, substitute, away))
    yield ()
  }
