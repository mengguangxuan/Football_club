package services.system

import services.tactics.api.SaveTacticMessage
import services.tactics.objects.TacticId
import cats.effect.IO
import io.circe.syntax.*
import scala.util.Using
import services.matches.objects.*
import services.matches.objects.apiTypes.Player
import services.career.objects.CareerError
import services.career.objects.apiTypes.WorldUpdate
import services.matches.api.*
import SmokeData.*
import services.timeline.api.ResolveRevisionMessage
import services.timeline.objects.ReadAt

private[system] object GrfMatchSmoke:
  final case class Played(finished: WorldUpdate, result: Match, firstSnapshot: ReadAt)

private[system] final class GrfMatchSmoke(database: Database, routes: SmokeRoutes):
  import routes.*
  import GrfMatchSmoke.Played

  def play(reached: WorldUpdate): IO[Played] =
    for
      _ <- reject("startmatch", StartMatchMessage(write(reached, "invalid-start"), world.value, fixture,
        a.copy(lineup = a.lineup.copy(starters = a.lineup.starters.updated(1, a.lineup.starters.head))), b), 400)
      startMatch = StartMatchMessage(write(reached, "start"), world.value, fixture, a, b.copy(tacticId = TacticId("opening-away")))
      rollback = CareerError.InvalidState("Injected rollback after match start")
      aborted <- database.runTransaction[CareerError, Unit](c => startMatch.plan(c).map(_.flatMap(_ => Left(rollback))))
      unchanged <- database.runTransaction(GetMatchMessage(world, fixture, None).plan)
      frame <- database.runTransaction(ResolveRevisionMessage(world, None).plan)
      _ <- IO(assert(aborted == Left(rollback) && unchanged.exists(_.state == MatchState.Scheduled) &&
        frame.exists(_.revision == reached.revision)))
      opened <- send[StartMatchMessage, WorldUpdate]("startmatch", startMatch)
      replay <- send[StartMatchMessage, WorldUpdate]("startmatch", startMatch)
      _ <- IO(assert(replay == opened && opened.revision == reached.revision + 1))
      ready <- correctStarters(opened)
      half <- firstHalf(ready)
      (played, firstSnapshot, window) = half
      changed <- substituteAtBreak(played)
      finished <- send[AdvanceMatchMessage, WorldUpdate]("advancematch",
        AdvanceMatchMessage(write(changed, "second-half"), world.value, fixture, confirmWindow = Some(window)))
      result <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None))
      initial <- read[Vector[Player]]("getmatchplayers", "matchId" -> fixture.asJson, "teamId" -> home.asJson,
        "revision" -> opened.revision.asJson)
      _ <- IO(assert(initial.nonEmpty && initial.forall(_.teamId == home) && initial.forall(_.playedMs == 0)))
      closedEngineState <- hasEngineState
      endAt <- send[ResolveRevisionMessage, ReadAt]("resolverevision", ResolveRevisionMessage(world))
      _ <- IO(assert(endAt.instant == kickoff.plusSeconds(105 * 60), endAt))
      _ <- IO(assert(!closedEngineState, "A finished match needs no continuation state"))
    yield Played(finished, result, firstSnapshot)

  private def firstHalf(ready: WorldUpdate): IO[(WorldUpdate, ReadAt, Int)] =
    val firstMove = AdvanceMatchMessage(write(ready, "first"), world.value, fixture)
    for
      played <- send[AdvanceMatchMessage, WorldUpdate]("advancematch", firstMove)
      retry <- send[AdvanceMatchMessage, WorldUpdate]("advancematch", firstMove)
      _ <- IO(assert(retry == played))
      engineState <- hasEngineState
      _ <- IO(assert(engineState, "GRF should persist a continuation state"))
      firstSnapshot <- send[ResolveRevisionMessage, ReadAt]("resolverevision", ResolveRevisionMessage(world, Some(played.revision)))
      firstPlayback <- send[GetMatchPlaybackMessage, Vector[MatchFrame]]("getmatchplayback",
        GetMatchPlaybackMessage(world, fixture, ready.revision, played.revision))
      halfFixture <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, Some(played.revision)))
      progress = halfFixture.state match
        case MatchState.Playing(detail) => detail
        case _ => throw new AssertionError("Expected half time")
      _ <- IO(assert(firstSnapshot.revision == played.revision && firstPlayback.isEmpty &&
        progress.phase == ManagerPhase.HalfTime))
      _ <- reject("advancematch", firstMove.copy(matchId = MatchId("other")), 409)
    yield (played, firstSnapshot, progress.windowId.get)

  private def substituteAtBreak(played: WorldUpdate): IO[WorldUpdate] =
    for
      revisedWorld <- send[SaveTacticMessage, WorldUpdate]("savetactic", SaveTacticMessage(write(played, "revised-tactic"), world.value, home, SmokeData.proposalFor(revised)))
      _ <- reject("changematchplan", ChangeMatchPlanMessage(write(revisedWorld, "unknown-tactic"), world.value, fixture, home,
        a.copy(tacticVersion = 99)), 404)
      changedLineup = a.lineup.copy(starters = a.lineup.starters.updated(10, LineupAssignment(slots(10).id, substitute)), substitutes = Vector.empty)
      changed <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
        ChangeMatchPlanMessage(write(revisedWorld, "substitute"), world.value, fixture, home, a.copy(lineup = changedLineup)))
      _ <- verifyBreak(changed.revision)
    yield changed

  private def correctStarters(opened: WorldUpdate): IO[WorldUpdate] =
    val correction = a.copy(lineup = Lineup(a.lineup.starters.updated(10, LineupAssignment(slots(10).id, substitute)), Vector.empty))
    for
      _ <- reject("changematchplan", ChangeMatchPlanMessage(write(opened, "away-edit"), world.value, fixture, away, b), 409)
      corrected <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
        ChangeMatchPlanMessage(write(opened, "correct-start"), world.value, fixture, home, correction))
      correctedFixture <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None))
      correctedDetail = correctedFixture.state match
        case MatchState.Playing(detail) => detail
        case _ => throw new AssertionError("Expected a pre-simulation lineup")
      registered <- database.runTransaction(GetMatchPlayersMessage(ReadAt(world, corrected.revision, kickoff), fixture, home).plan).map(_.toOption.get)
      _ <- IO {
        val detail = correctedDetail
        assert(registered.forall(p => p.playedSeconds == 0 && !p.started))
        assert(registered.exists(p => p.athleteId == homeRoster(10).id && p.status == LineupStatus.Substitute))
        assert(registered.exists(p => p.athleteId == substitute && p.status == LineupStatus.OnField(slots(10).id)))
        assert(detail.events.isEmpty && detail.openingPlans.size == 2 && detail.playerStates.isEmpty)
        assert(detail.substitutions(home) == 0 && detail.openingPlans.head.lineup.substitutes == Vector(homeRoster(10).id))
      }
      restored <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
        ChangeMatchPlanMessage(write(corrected, "restore-start"), world.value, fixture, home, a))
    yield restored

  private def verifyBreak(revision: Long): IO[Unit] =
    for
      afterChange <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None))
      atBreak = afterChange.state match
        case MatchState.Playing(detail) => detail
        case _ => throw new AssertionError("Expected half-time")
      atBreakPlayers <- database.runTransaction(GetMatchPlayersMessage(ReadAt(world, revision, kickoff), fixture, home).plan).map(_.toOption.get)
      _ <- IO {
        val off = atBreakPlayers.find(_.athleteId == homeRoster(10).id).get
        val on = atBreakPlayers.find(_.athleteId == substitute).get
        assert(off.started && off.status == LineupStatus.OnField(slots(10).id) && off.playedSeconds == 2700)
        assert(!on.started && on.status == LineupStatus.Substitute && on.playedSeconds == 0)
        assert(!atBreak.appearances.exists(_.athleteId == substitute) && atBreak.substitutions(home) == 0 && atBreak.pending.size == 1)
      }
    yield ()

  private def hasEngineState: IO[Boolean] = database.run { connection => IO.blocking {
    Using.resource(connection.prepareStatement("""
      SELECT 1 FROM football_match_engine_state WHERE world_id = ? AND match_id = ? AND length(snapshot) > 0
      """)) { statement =>
      statement.setString(1, world.value)
      statement.setString(2, fixture.value)
      Using.resource(statement.executeQuery())(_.next())
    }
  }}
