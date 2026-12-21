package services.training.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.training.tables.TrainingTable.TrainingTableInitializer

case object InitializeTrainingMessage extends APIMessage[Unit]:
  def plan(c: Connection): IO[Unit] =
    TrainingTableInitializer.initialize(c)
