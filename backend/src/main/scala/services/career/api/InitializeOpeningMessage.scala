package services.career.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.career.tables.OpeningTable.OpeningTableInitializer

case object InitializeOpeningMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    OpeningTableInitializer.initialize(connection)
