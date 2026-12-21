package services.career.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.career.tables.OpeningTable.OpeningTableInitializer
import services.career.tables.CareerTable.CareerTableInitializer

case object InitializeCareerMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    CareerTableInitializer.initialize(connection) *> OpeningTableInitializer.initialize(connection)
