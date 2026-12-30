package services.finance.api

import cats.effect.IO
import java.sql.Connection
import services.finance.tables.TransferLedgerTable.TransferLedgerTableInitializer
import services.system.api.NoRequestMessage
import services.finance.tables.ClubDecisionTable.ClubDecisionTableInitializer

final case class InitializeFinanceMessage() extends NoRequestMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    TransferLedgerTableInitializer.initialize(connection) *> ClubDecisionTableInitializer.initialize(connection)
