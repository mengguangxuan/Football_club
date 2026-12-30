package services.tactics.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.NoRequestMessage
import services.tactics.tables.TacticTable.TacticTableInitializer

final case class InitializeTacticsMessage() extends NoRequestMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    TacticTableInitializer.initialize(connection)
