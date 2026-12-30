package services.training.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.NoRequestMessage
import services.training.tables.TrainingTable.TrainingTableInitializer

final case class InitializeTrainingMessage() extends NoRequestMessage[Unit]:
  def plan(c: Connection): IO[Unit] =
    TrainingTableInitializer.initialize(c)
