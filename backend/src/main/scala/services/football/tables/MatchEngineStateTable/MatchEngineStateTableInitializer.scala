package services.football.tables.MatchEngineStateTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[football] object MatchEngineStateTableInitializer:
  private val initializeSql = """
    CREATE TABLE IF NOT EXISTS football_match_engine_state (
      world_id TEXT NOT NULL,
      match_id TEXT NOT NULL,
      snapshot BLOB NOT NULL,
      PRIMARY KEY (world_id, match_id)
    )
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      statement.executeUpdate(initializeSql)
      ()
    }
  }
