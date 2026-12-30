package services.career.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.NoRequestMessage
import services.career.tables.OpeningTable.OpeningTableInitializer
import services.career.tables.CareerTable.CareerTableInitializer

final case class InitializeCareerMessage() extends NoRequestMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    CareerTableInitializer.initialize(connection) *> OpeningTableInitializer.initialize(connection)
