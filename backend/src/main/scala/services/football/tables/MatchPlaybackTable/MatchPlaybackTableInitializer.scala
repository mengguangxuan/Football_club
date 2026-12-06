package services.football.tables.MatchPlaybackTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

object MatchPlaybackTableInitializer:
  private val initializeSql = """
    CREATE TABLE IF NOT EXISTS football_match_playback (
      world_id TEXT NOT NULL,
      match_id TEXT NOT NULL,
      end_minute INTEGER NOT NULL,
      revision INTEGER NOT NULL,
      frames TEXT NOT NULL,
      PRIMARY KEY (world_id, match_id, end_minute),
      FOREIGN KEY (world_id, revision) REFERENCES football_world_frames(world_id, revision)
    )
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      statement.executeUpdate(initializeSql)
      ()
    }
  }
