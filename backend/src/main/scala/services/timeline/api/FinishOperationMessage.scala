package services.timeline.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.career.objects.CareerError.*
import services.system.api.APIMessage
import services.career.objects.apiTypes.WorldUpdate
import services.timeline.objects.Operation
import services.timeline.tables.OperationTable.OperationTable
import services.timeline.tables.RevisionTable.RevisionTable
import services.timeline.tables.TimelineEventTable.TimelineEventTable
import services.timeline.utils.OperationRules

final case class FinishOperationMessage(operation: Operation.Pending)
    extends APIMessage[Either[CareerError, WorldUpdate]]:
  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val base = operation.base
    OperationRules.current(connection, operation).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(at) =>
        for
          steps <- RevisionTable.page(connection, at.worldId, base.revision, at.revision, Int.MaxValue)
          facts <- TimelineEventTable.list(connection, at.worldId, base.revision, at.revision)
          complete = steps.nonEmpty && steps.size.toLong == at.revision - base.revision &&
            steps.forall(_._2 == operation.write.operationId) && steps.last._1 == at &&
            steps.map(_._1.revision) == facts.map(_._1).distinct
          result <- if !complete then IO.pure(Left(InvalidState("Incomplete operation")))
            else
              val receipt = WorldUpdate(at.worldId, at.revision, facts.map(_._2))
              OperationTable.finish(connection, operation, receipt).as(Right(receipt))
        yield result
    }
