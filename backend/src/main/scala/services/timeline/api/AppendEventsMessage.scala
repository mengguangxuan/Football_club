package services.timeline.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.career.objects.CareerError.*
import services.system.api.APIMessage
import services.career.objects.CareerEvent
import services.timeline.objects.WriteStep
import services.timeline.tables.TimelineEventTable.TimelineEventTable

final case class AppendEventsMessage(step: WriteStep, events: Vector[CareerEvent])
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] =
    if events.isEmpty || (step.at.revision == 0) != events.contains(CareerEvent.Created) then
      IO.pure(Left(InvalidInput("Invalid revision events")))
    else ValidateStepMessage(step).plan(connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(_) => TimelineEventTable.append(connection, step, events).as(Right(()))
    }
