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

/** Real GRF, one connection per operation, no legacy snapshots or replay tables. */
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
      ChangeRegisteredMatchPlanMessage(write(v, name), actor, fixture, home, selection)
    for
      _ <- db.initialize(VersionedStore.initialize)
      created <- ok(CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), actor, opening))
      early = StartRegisteredMatchMessage(write(created, "early"), actor, fixture, initial, opponent)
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
      _ <- reject(TransferRegisteredAthleteMessage(write(opened, "move"), actor, substitute, away))
      _ <- reject(AppointRegisteredCoachMessage(write(opened, "coach"), actor, home, coach, CoachControl.Computer))
      _ <- reject(AdvanceWorldMessage(write(opened, "skip"), actor, kickoff.plusSeconds(1)))
      _ <- reject(draft(opened, "other-side", opponent).copy(teamId = away))
      corrected <- ok(draft(opened, "correct", change))
      restored <- ok(draft(corrected, "restore", initial))
      ten <- ok(AdvanceRegisteredMatchMessage(write(restored, "ten"), actor, fixture, 10000))
      twenty <- ok(AdvanceRegisteredMatchMessage(write(ten, "twenty"), actor, fixture, 20000))
      preview <- ok(draft(twenty, "preview", change))
      cancelled <- ok(draft(preview, "cancel", initial))
      requested <- ok(draft(cancelled, "request", first))
      stopped <- ok(AdvanceRegisteredMatchMessage(write(requested, "stop"), actor, fixture))
      stoppedAt <- read
      restart <- ok(GetRegisteredMatchMessage(stoppedAt, fixture))
      waiting = restart.state.asInstanceOf[MatchState.Playing].detail
      restartProgress = waiting.manager.get
      _ <- IO(assert(restartProgress.phase == ManagerPhase.FirstHalf && waiting.substitutionsHome == 0 &&
        restartProgress.pending.size == 1 && restartProgress.windowId.isDefined))
      half <- ok(AdvanceRegisteredMatchMessage(write(stopped, "half"), actor, fixture, confirmWindow = restartProgress.windowId))
      halfAt <- read
      paused <- ok(GetRegisteredMatchMessage(halfAt, fixture))
      detail = paused.state.asInstanceOf[MatchState.Playing].detail
      progress = detail.manager.get
      window = progress.windowId.get
      _ <- IO(assert(progress.phase == ManagerPhase.HalfTime && progress.pending.isEmpty && detail.substitutionsHome == 1))
      _ <- reject(draft(half, "reentry", initial))
      pending <- ok(draft(half, "replace", second))
      finish = AdvanceRegisteredMatchMessage(write(pending, "finish"), actor, fixture, confirmWindow = Some(window))
      _ <- reject(finish.copy(confirmWindow = Some(window + 1)))
      failed <- db.runTransaction(c => finish.plan(c).map(_.flatMap { _ =>
        Left(CareerError.InvalidState("Injected failure after settlement")): Either[CareerError, Unit]
      }))
      before <- read
      _ <- IO(assert(failed.left.exists(_ == CareerError.InvalidState("Injected failure after settlement")) &&
        before.revision == pending.revision, failed))
      _ <- reject(GetRegisteredMatchReportMessage(before, fixture))
      saved <- ok(finish)
      again <- ok(finish)
      _ <- reject(finish.copy(write = write(saved, "again")))
      current <- read
      game <- ok(GetRegisteredMatchMessage(current, fixture))
      full = game.state.asInstanceOf[MatchState.Finished].detail.get
      players = full.manager.get.players
      report <- ok(GetRegisteredMatchReportMessage(current, fixture))
      _ <- reject(GetRegisteredMatchReportMessage(halfAt, fixture))
      original <- ok(GetRegisteredMatchMessage(base, fixture))
      past <- ok(GetAthletesMessage(before, registered.map(_.id).toSet))
      now <- ok(GetAthletesMessage(current, registered.map(_.id).toSet))
      standings <- ok(GetStandingsMessage(current, season))
      _ <- IO {
        assert(saved == again && saved.events == Vector(CareerEvent.MatchFinished(fixture)))
        assert(original.state.asInstanceOf[MatchState.Playing].detail.manager.contains(ManagerProgress.initial))
        assert(full.participants.toSet == registered.toSet && past.toSet == registered.toSet)
        assert(full.substitutionsHome == 2 && full.plans.size == 4 && full.frames.isEmpty)
        assert(players.find(_.athleteId == extra.id).exists(p => p.enteredMs.contains(restartProgress.matchTimeMs)
          && p.playedMs == 5400000 - restartProgress.matchTimeMs && p.fitness.isDefined && p.cards.isDefined))
        assert(players.find(_.athleteId == substitute).exists(p => p.enteredMs.contains(2700000) && p.playedMs == 2700000))
        assert(players.find(_.athleteId == homeRoster(10).id).exists(_.leftMs.contains(2700000)))
        assert(players.find(_.athleteId == awayBench).exists(_.enteredMs.isEmpty))
        assert(full.appearances.size == 24 && report.players.size == 24)
        assert(report.teams.flatMap(_.goals) == Vector(full.score.homeGoals, full.score.awayGoals))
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
