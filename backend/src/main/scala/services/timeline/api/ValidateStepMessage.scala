package services.timeline.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.career.objects.CareerError.*
import services.system.api.APIMessage
import services.timeline.objects.WriteStep
import services.timeline.utils.OperationRules

final case class ValidateStepMessage(step: WriteStep) extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] =
    OperationRules.current(connection, step.operation).map(_.flatMap(at =>
      Either.cond(at == step.at, (), Conflict("Step is no longer active"))))
