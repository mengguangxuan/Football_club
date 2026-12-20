package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.matches.tables.MatchVersionTable.MatchVersionTableInitializer

case object InitializeMatchVersionsMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    MatchVersionTableInitializer.initialize(connection)
