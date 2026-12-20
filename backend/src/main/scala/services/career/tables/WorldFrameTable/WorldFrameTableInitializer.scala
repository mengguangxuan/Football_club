package services.career.tables.WorldFrameTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using
import services.matches.tables.MatchReportTable.MatchReportTableInitializer
import services.matches.tables.MatchEngineStateTable.MatchEngineStateTableInitializer
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTableInitializer
import services.matches.tables.MatchReplayTable.MatchReplayTableInitializer

object WorldFrameTableInitializer:
  private val initializeSql = """
    CREATE TABLE IF NOT EXISTS football_world_frames (
      world_id TEXT NOT NULL,
      revision INTEGER NOT NULL CHECK(revision >= 0),
      world_second INTEGER NOT NULL,
      world_nano INTEGER NOT NULL,
      payload TEXT NOT NULL,
      operation_id TEXT,
      request_key TEXT,
      receipt TEXT,
      PRIMARY KEY (world_id, revision),
      UNIQUE (world_id, operation_id)
    )
    """

  private val timelineIndexSql = """
    CREATE INDEX IF NOT EXISTS football_world_time
    ON football_world_frames(world_id, world_second, world_nano, revision)
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      statement.executeUpdate(initializeSql)
      statement.executeUpdate(timelineIndexSql)
      ()
    }
  } *> MatchReplayTableInitializer.initialize(connection) *> MatchPlaybackTableInitializer.initialize(connection) *>
    MatchEngineStateTableInitializer.initialize(connection) *> MatchReportTableInitializer.initialize(connection)
