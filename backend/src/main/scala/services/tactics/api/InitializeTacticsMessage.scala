package services.tactics.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.tactics.tables.TacticTable.TacticTableInitializer

case object InitializeTacticsMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    TacticTableInitializer.initialize(connection)
