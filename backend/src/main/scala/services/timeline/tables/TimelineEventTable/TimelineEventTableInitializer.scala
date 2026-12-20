package services.timeline.tables.TimelineEventTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[timeline] object TimelineEventTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS timeline_events (
        world_id TEXT NOT NULL,
        revision INTEGER NOT NULL,
        seq INTEGER NOT NULL CHECK (seq >= 0),
        kind TEXT NOT NULL,
        team_id TEXT,
        athlete_id TEXT,
        match_id TEXT,
        payload TEXT NOT NULL,
        PRIMARY KEY (world_id, revision, seq),
        FOREIGN KEY (world_id, revision)
          REFERENCES timeline_revisions(world_id, revision)
      )
      """,
    """
      CREATE INDEX IF NOT EXISTS timeline_by_athlete ON timeline_events
        (world_id, athlete_id, revision, seq)
      """,
    """
      CREATE INDEX IF NOT EXISTS timeline_by_team ON timeline_events
        (world_id, team_id, revision, seq)
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
