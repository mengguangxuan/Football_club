package services.system

import cats.effect.IO
import scala.util.Using
import services.matches.objects.*
import services.career.api.GetWorldMessage
import services.career.objects.CareerSnapshot
import services.career.objects.apiTypes.WorldUpdate
import services.matches.api.*
import SmokeData.*

private[system] object GrfMatchSmoke:
  final case class Played(finished: WorldUpdate, result: Match, firstSnapshot: CareerSnapshot, firstPlayback: Vector[MatchFrame])

private[system] final class GrfMatchSmoke(database: Database, routes: SmokeRoutes):
  import routes.*
  import GrfMatchSmoke.Played

  def play(reached: WorldUpdate): IO[Played] =
    for
      _ <- reject("startmatch", StartMatchMessage(write(reached, "invalid-start"), fixture,
        a.copy(lineup = a.lineup.copy(starters = a.lineup.starters.updated(1, a.lineup.starters.head))), b), 400)
      opened <- send[StartMatchMessage, WorldUpdate]("startmatch", StartMatchMessage(write(reached, "start"), fixture, a, b))
      ready <- correctStarters(opened)
      half <- firstHalf(ready)
      (played, firstSnapshot, firstPlayback) = half
      changed <- substituteAtBreak(played)
      finished <- send[AdvanceMatchMessage, WorldUpdate]("advancematch",
        AdvanceMatchMessage(write(changed, "second-half"), fixture))
      result <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None))
      closedEngineState <- hasEngineState
      _ <- IO(assert(!closedEngineState, "A finished match needs no continuation state"))
    yield Played(finished, result, firstSnapshot, firstPlayback)

  private def firstHalf(ready: WorldUpdate): IO[(WorldUpdate, CareerSnapshot, Vector[MatchFrame])] =
    val firstMove = AdvanceMatchMessage(write(ready, "first"), fixture)
    for
      played <- send[AdvanceMatchMessage, WorldUpdate]("advancematch", firstMove)
      retry <- send[AdvanceMatchMessage, WorldUpdate]("advancematch", firstMove)
      _ <- IO(assert(retry == played))
      engineState <- hasEngineState
      _ <- IO(assert(engineState, "GRF should persist a continuation state"))
      firstSnapshot <- send[GetWorldMessage, CareerSnapshot]("getworld", GetWorldMessage(world, Some(played.revision)))
      firstPlayback <- send[GetMatchPlaybackMessage, Vector[MatchFrame]]("getmatchplayback",
        GetMatchPlaybackMessage(world, fixture, 0, 45))
      _ <- IO {
        assert(firstSnapshot.revision == played.revision)
        assert(firstPlayback.size == 541)
        assert(firstPlayback.forall(_.players.size == 22))
        assert(firstPlayback.map(_.ball.position).distinct.size > 1)
        assert(firstPlayback.forall(f => f.motion.exists(_.map(_.athleteId) == f.players.map(_.athleteId)) &&
          f.ball.height.isDefined && f.phase.isDefined && f.engineStep.isDefined &&
          f.control.exists(_.controller.forall(id => f.players.exists(_.athleteId == id)))))
        assert(firstPlayback.head.clock.minute == 0 && firstPlayback.head.clock.second.contains(0))
        assert(firstPlayback.last.clock.minute == 45 && firstPlayback.last.clock.second.contains(0))
      }
      _ <- reject("advancematch", firstMove.copy(matchId = MatchId("other")), 409)
    yield (played, firstSnapshot, firstPlayback)

  private def substituteAtBreak(played: WorldUpdate): IO[WorldUpdate] =
    for
      revisedWorld <- send[SaveTacticMessage, WorldUpdate]("savetactic", SaveTacticMessage(write(played, "revised-tactic"), revised))
      _ <- reject("changematchplan", ChangeMatchPlanMessage(write(revisedWorld, "grf-live-tactic"), fixture, home,
        a.copy(tacticVersion = 2)), 400)
      changedLineup = a.lineup.copy(starters = a.lineup.starters.updated(10, LineupAssignment("s10", substitute)), substitutes = Vector.empty)
      changed <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
        ChangeMatchPlanMessage(write(revisedWorld, "substitute"), fixture, home, a.copy(lineup = changedLineup)))
      _ <- reject("changematchplan", ChangeMatchPlanMessage(write(changed, "illegal-return"), fixture, home, a), 400)
      _ <- verifyBreak
    yield changed

  private def correctStarters(opened: WorldUpdate): IO[WorldUpdate] =
    val correction = b.copy(lineup = Lineup(b.lineup.starters.updated(10, LineupAssignment("s10", awayBench)), Vector.empty))
    for
      corrected <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
        ChangeMatchPlanMessage(write(opened, "correct-start"), fixture, away, correction))
      correctedFixture <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None))
      correctedDetail = correctedFixture.state match
        case MatchState.Playing(detail) => detail
        case _ => throw new AssertionError("Expected a pre-simulation lineup")
      registered <- database.run(GetMatchPlayersMessage(fixture, correctedDetail, away).plan)
      _ <- IO {
        val detail = correctedDetail
        assert(registered.forall(p => p.playedSeconds == 0 && !p.started))
        assert(registered.exists(p => p.athleteId == awayOff && p.status == LineupStatus.Substitute))
        assert(registered.exists(p => p.athleteId == awayBench && p.status == LineupStatus.OnField("s10")))
        assert(detail.events.isEmpty && detail.plans.size == 2 && detail.appearances.isEmpty)
        assert(detail.substitutionsAway == 0 && detail.plans.last.lineup.substitutes == Vector(awayOff))
      }
      restored <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
        ChangeMatchPlanMessage(write(corrected, "restore-start"), fixture, away, b))
      ready <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
        ChangeMatchPlanMessage(write(restored, "final-start"), fixture, away,
          correction.copy(lineup = correction.lineup.copy(substitutes = Vector(awayOff)))))
    yield ready

  private def verifyBreak: IO[Unit] =
    for
      afterChange <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None))
      atBreak = afterChange.state match
        case MatchState.Playing(detail) => detail
        case _ => throw new AssertionError("Expected half-time")
      atBreakPlayers <- database.run(GetMatchPlayersMessage(fixture, atBreak, home).plan)
      _ <- IO {
        val off = atBreakPlayers.find(_.athleteId == homeRoster(10).id).get
        val on = atBreakPlayers.find(_.athleteId == substitute).get
        assert(off.started && off.status == LineupStatus.Withdrawn && off.playedSeconds == 2700)
        assert(!on.started && on.status == LineupStatus.OnField("s10") && on.playedSeconds == 0)
        assert(!atBreak.appearances.contains(substitute) && atBreak.substitutionsHome == 1)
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
