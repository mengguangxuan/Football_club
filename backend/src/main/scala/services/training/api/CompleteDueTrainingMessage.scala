package services.training.api

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.career.objects.CareerState
import services.career.objects.apiTypes.CareerChange
import services.system.api.APIMessage
import services.training.utils.TrainingRules

final case class CompleteDueTrainingMessage(state: CareerState, through: Instant) extends APIMessage[Vector[CareerChange]]:
  override def plan(connection: Connection): IO[Vector[CareerChange]] =
    TrainingRules.completeDue(connection, state, through)
