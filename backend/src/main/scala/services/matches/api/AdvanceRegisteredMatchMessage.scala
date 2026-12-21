package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import java.sql.Connection
import services.athlete.api.ApplyMatchFatigueMessage
import services.career.api.GetCareerMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.matches.objects.{ManagerPhase, MatchId, MatchState}
import services.matches.tables.MatchEngineStateTable.MatchEngineStateTable
import services.matches.tables.MatchReportTable.MatchReportTable
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.matches.utils.{FixtureRules, ManagerMatchEngine}
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, BeginOperationMessage, FinishOperationMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, TimelineCommand}

final case class AdvanceRegisteredMatchMessage(write: WorldWrite, actor: String, matchId: MatchId,
    targetMs: Int = 5400000, stopAtRestart: Boolean = false, confirmWindow: Option[Int] = None)
    extends APIMessage[Either[CareerError, WorldUpdate]]:
  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj("match" -> matchId.asJson, "targetMs" -> targetMs.asJson,
      "stopAtRestart" -> stopAtRestart.asJson, "confirmWindow" -> confirmWindow.asJson)
    (for
      career <- EitherT(GetCareerMessage(write.worldId, actor).plan(connection))
      operation <- EitherT(BeginOperationMessage(write, actor, TimelineCommand.AdvanceMatch, request).plan(connection))
      receipt <- operation match
        case Operation.Replay(previous) => EitherT.rightT[IO, CareerError](previous)
        case op: Operation.Pending => advance(connection, op, career.seed)
    yield receipt).value

  private def advance(c: Connection, op: Operation.Pending, seed: Long): EitherT[IO, CareerError, WorldUpdate] =
    val at = op.base
    for
      fixture <- EitherT(GetRegisteredMatchMessage(at, matchId).plan(c))
      detail <- EitherT.fromEither[IO](FixtureRules.current(fixture))
      _ <- EitherT.cond[IO](detail.manager.isDefined, (), CareerError.InvalidState("Missing manager progress"))
      snapshot <- EitherT.liftF(MatchEngineStateTable.read(c, at.worldId, matchId))
      result <- EitherT(ManagerMatchEngine.advance(at.worldId, seed, fixture, detail, snapshot,
        targetMs, stopAtRestart, confirmWindow))
      (stepped, _, saved, report) = result
      progress <- EitherT.fromOption[IO](stepped.manager, CareerError.InvalidState("Missing manager receipt"))
      finished = progress.phase == ManagerPhase.FullTime
      recorded = stepped.copy(appearances = progress.players.filter(_.enteredMs.isDefined).map(_.athleteId).toSet)
      state = if finished then MatchState.Finished(recorded.score, Some(recorded)) else MatchState.Playing(recorded)
      step <- EitherT(ReserveRevisionMessage(op, at.instant).plan(c))
      _ <- EitherT.liftF(MatchVersionTable.append(c, step, Vector(fixture.copy(state = state))))
      _ <- EitherT.liftF(report.fold(IO.unit) { (native, analysis) =>
        MatchReportTable.insert(c, at.worldId, matchId, step.at.revision, progress.build.get, native, analysis)
      })
      _ <- if finished then EitherT(ApplyMatchFatigueMessage(step, matchId).plan(c)) else EitherT.rightT[IO, CareerError](())
      _ <- EitherT.liftF(MatchEngineStateTable.save(c, at.worldId, matchId, saved))
      event = if finished then CareerEvent.MatchFinished(matchId) else CareerEvent.MatchChanged(matchId)
      _ <- EitherT(AppendEventsMessage(step, Vector(event)).plan(c))
      receipt <- EitherT(FinishOperationMessage(op).plan(c))
    yield receipt
