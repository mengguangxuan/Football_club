package services.timeline.utils

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.career.objects.CareerError.*
import services.timeline.objects.{Operation, ReadAt}
import services.timeline.tables.OperationTable.OperationTable
import services.timeline.tables.TimelineHeadTable.TimelineHeadTable

private[timeline] object OperationRules:
  private[timeline] def current(c: Connection, op: Operation.Pending): IO[Either[CareerError, ReadAt]] =
    if c ne op.connection then IO.pure(Left(Conflict("Operation belongs to another connection")))
    else OperationTable.find(c, op.write).flatMap {
      case Some(_) => IO.pure(Left(Conflict("Operation already completed")))
      case None => TimelineHeadTable.current(c, op.write.worldId).map(_.toRight(Missing("Unknown timeline")))
    }
