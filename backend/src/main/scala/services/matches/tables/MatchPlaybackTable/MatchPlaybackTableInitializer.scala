package services.matches.tables.MatchPlaybackTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[matches] object MatchPlaybackTableInitializer:
  private val initializeSql = """
    CREATE TABLE IF NOT EXISTS football_match_coordinates (
      world_id TEXT NOT NULL,
      match_id TEXT NOT NULL,
      revision INTEGER NOT NULL,
      frames TEXT NOT NULL,
      PRIMARY KEY (world_id, match_id, revision)
    )
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      statement.executeUpdate(initializeSql)
      ()
    }
  }
