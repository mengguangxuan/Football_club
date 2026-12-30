package services.accounts.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.NoRequestMessage
import services.accounts.tables.AccountTable.AccountTableInitializer
import services.accounts.tables.SessionTable.SessionTableInitializer
import services.accounts.tables.ClubCatalogTable.ClubCatalogTableInitializer

final case class InitializeAccountsMessage() extends NoRequestMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    AccountTableInitializer.initialize(connection) *>
    SessionTableInitializer.initialize(connection) *>
    ClubCatalogTableInitializer.initialize(connection)
