package services.football.tables.OpeningTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

object OpeningTableInitializer:
  private val initializeSql = """
    CREATE TABLE IF NOT EXISTS imported_openings (
      id TEXT PRIMARY KEY, league TEXT NOT NULL, imported_at INTEGER NOT NULL, payload TEXT NOT NULL
    )
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement())(_.executeUpdate(initializeSql))
    ()
  }
