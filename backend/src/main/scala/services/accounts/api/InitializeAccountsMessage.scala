package services.accounts.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.accounts.tables.AccountTable.AccountTableInitializer
import services.accounts.tables.SessionTable.SessionTableInitializer
import services.accounts.tables.ClubCatalogTable.ClubCatalogTableInitializer

case object InitializeAccountsMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    AccountTableInitializer.initialize(connection) *>
    SessionTableInitializer.initialize(connection) *>
    ClubCatalogTableInitializer.initialize(connection)
