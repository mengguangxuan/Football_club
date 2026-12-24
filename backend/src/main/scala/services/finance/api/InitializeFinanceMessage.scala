package services.finance.api

import cats.effect.IO
import java.sql.Connection
import services.finance.tables.TransferLedgerTable.TransferLedgerTableInitializer
import services.system.api.APIMessage
import services.finance.tables.ClubDecisionTable.ClubDecisionTableInitializer

case object InitializeFinanceMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    TransferLedgerTableInitializer.initialize(connection) *> ClubDecisionTableInitializer.initialize(connection)
