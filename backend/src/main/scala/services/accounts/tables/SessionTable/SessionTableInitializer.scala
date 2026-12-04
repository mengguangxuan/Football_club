package services.accounts.tables.SessionTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

object SessionTableInitializer:
  private val initializeSql = """
    CREATE TABLE IF NOT EXISTS account_sessions (
      token_hash TEXT PRIMARY KEY, account_id TEXT NOT NULL, expires_at INTEGER NOT NULL
    )
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement())(_.executeUpdate(initializeSql))
    ()
  }
