package services.timeline.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import java.sql.Connection
import services.career.api.GetCareerMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.system.api.APIMessage
import services.timeline.objects.{Operation, TimelineCommand, WriteStep}

/** One authenticated operation at the current calendar instant. The caller owns the transaction. */
trait TimelineWrite extends APIMessage[Either[CareerError, WorldUpdate]]:
  def write: WorldWrite
  def actor: String
  protected def command: TimelineCommand
  protected def operationKey: Json
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]]

  final def plan(c: Connection): IO[Either[CareerError, WorldUpdate]] =
    (for
      career <- EitherT(GetCareerMessage(write.worldId, actor).plan(c))
      operation <- EitherT(BeginOperationMessage(write, actor, command, operationKey).plan(c))
      receipt <- operation match
        case Operation.Replay(previous) => EitherT.rightT[IO, CareerError](previous)
        case op: Operation.Pending =>
          for
            step <- EitherT(ReserveRevisionMessage(op, op.base.instant).plan(c))
            events <- execute(c, step, career.seed)
            _ <- EitherT(AppendEventsMessage(step, events).plan(c))
            _ <- ActivityTime.elapse(c, op, actor, command, step.at, events, career.seed)
            saved <- EitherT(FinishOperationMessage(op).plan(c))
          yield saved
    yield receipt).value
