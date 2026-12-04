package services.accounts.tables.AccountTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

object AccountTableInitializer:
  private val initializeSql = """
    CREATE TABLE IF NOT EXISTS accounts (
      id TEXT PRIMARY KEY, username TEXT NOT NULL UNIQUE COLLATE NOCASE,
      salt TEXT NOT NULL, password_hash TEXT NOT NULL, club_id TEXT
    )
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement())(_.executeUpdate(initializeSql))
    ()
  }
