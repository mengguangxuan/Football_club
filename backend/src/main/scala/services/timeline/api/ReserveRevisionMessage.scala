package services.timeline.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.career.objects.CareerError.*
import services.system.api.APIMessage
import java.time.Instant
import services.timeline.objects.{Operation, ReadAt, WriteStep}
import services.timeline.tables.RevisionTable.RevisionTable
import services.timeline.tables.TimelineHeadTable.TimelineHeadTable
import services.timeline.utils.OperationRules

final case class ReserveRevisionMessage(operation: Operation.Pending, instant: Instant)
    extends APIMessage[Either[CareerError, WriteStep]]:
  def plan(connection: Connection): IO[Either[CareerError, WriteStep]] =
    val prepare = if operation.base.revision == -1 && (operation.connection eq connection) then
      TimelineHeadTable.create(connection, operation.base.worldId, operation.base.instant)
    else IO.unit
    prepare *> OperationRules.current(connection, operation).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(at) if !operation.calendar && (instant != at.instant || at != operation.base) =>
        IO.pure(Left(InvalidInput("Only a calendar operation may change time or write several revisions")))
      case Right(at) if instant.isBefore(at.instant) || at.revision == Long.MaxValue =>
        IO.pure(Left(InvalidInput("Invalid time or revision")))
      case Right(at) =>
        TimelineHeadTable.advance(connection, at, instant).flatMap {
          case false => IO.pure(Left(Conflict("Concurrent timeline update")))
          case true =>
            val step = new WriteStep(operation, at, ReadAt(at.worldId, at.revision + 1, instant))
            RevisionTable.insert(connection, step).as(Right(step))
        }
    }
