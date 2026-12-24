package services.finance.api

import cats.effect.IO
import java.sql.Connection
import services.finance.tables.TransferLedgerTable.TransferLedgerTableInitializer
import services.system.api.APIMessage

case object InitializeFinanceMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] = TransferLedgerTableInitializer.initialize(connection)
