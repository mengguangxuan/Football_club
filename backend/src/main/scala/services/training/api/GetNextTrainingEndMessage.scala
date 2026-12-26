package services.training.api

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.system.api.APIMessage
import services.timeline.objects.ReadAt
import services.training.objects.TrainingState
import services.training.tables.TrainingTable.TrainingTable

final case class GetNextTrainingEndMessage(at: ReadAt) extends APIMessage[Option[Instant]]:
  def plan(c: Connection): IO[Option[Instant]] =
    TrainingTable.read(c, at).map(_.filter(_.state == TrainingState.Scheduled).map(_.endsAt).minOption)
