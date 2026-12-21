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
import services.matches.objects.MatchId
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTable
import services.matches.tables.MatchEngineStateTable.MatchEngineStateTable
import services.matches.tables.MatchReportTable.MatchReportTable
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.matches.utils.{FixtureRules, ManagerMatchEngine}
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, BeginOperationMessage, FinishOperationMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, TimelineCommand}

final case class AdvanceRegisteredMatchMessage(write: WorldWrite, actor: String, matchId: MatchId,
    targetMs: Int = 5400000, stopAtRestart: Boolean = false, confirmWindow: Option[Int] = None, recordPlayback: Boolean = false)
    extends APIMessage[Either[CareerError, WorldUpdate]]:
  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj("match" -> matchId.asJson, "targetMs" -> targetMs.asJson,
      "stopAtRestart" -> stopAtRestart.asJson, "confirmWindow" -> confirmWindow.asJson,
      "recordPlayback" -> recordPlayback.asJson)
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
      fixture <- EitherT(GetMatchMessage(at, matchId).plan(c))
      detail <- EitherT.fromEither[IO](FixtureRules.current(fixture))
      snapshot <- EitherT.liftF(MatchEngineStateTable.read(c, at.worldId, matchId))
      result <- EitherT(ManagerMatchEngine.advance(at.worldId, seed, fixture, detail, snapshot,
        targetMs, stopAtRestart, confirmWindow, recordPlayback))
      step <- EitherT(ReserveRevisionMessage(op, at.instant).plan(c))
      _ <- EitherT.liftF(MatchVersionTable.append(c, step.at.worldId, step.at.revision, Vector(result.fixture)))
      _ <- EitherT.liftF(MatchPlaybackTable.append(c, at.worldId, matchId, step.at.revision, result.frames))
      _ <- EitherT.liftF(result.report.fold(IO.unit) { (native, analysis) =>
        MatchReportTable.insert(c, at.worldId, matchId, native, analysis(step.at.revision))
      })
      _ <- if result.finished then EitherT(ApplyMatchFatigueMessage(step, matchId).plan(c)) else EitherT.rightT[IO, CareerError](())
      _ <- EitherT.liftF(MatchEngineStateTable.save(c, at.worldId, matchId, result.snapshot))
      _ <- EitherT(AppendEventsMessage(step, Vector(result.event)).plan(c))
      receipt <- EitherT(FinishOperationMessage(op).plan(c))
    yield receipt
