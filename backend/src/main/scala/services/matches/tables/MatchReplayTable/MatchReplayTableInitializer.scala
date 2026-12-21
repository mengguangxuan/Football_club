package services.matches.tables.MatchReplayTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[matches] object MatchReplayTableInitializer:
  private val initializeSql = """
    CREATE TABLE IF NOT EXISTS football_match_replay_chunks (
      world_id TEXT NOT NULL,
      revision INTEGER NOT NULL,
      match_id TEXT NOT NULL,
      event_end INTEGER NOT NULL,
      frame_end INTEGER NOT NULL,
      events TEXT NOT NULL,
      frames TEXT NOT NULL,
      PRIMARY KEY (world_id, revision, match_id),
      FOREIGN KEY (world_id, revision) REFERENCES football_world_frames(world_id, revision)
    )
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      statement.executeUpdate(initializeSql)
      ()
    }
  }
