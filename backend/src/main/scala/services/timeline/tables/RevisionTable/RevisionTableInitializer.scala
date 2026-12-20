package services.timeline.tables.RevisionTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[timeline] object RevisionTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS timeline_revisions (
        world_id TEXT NOT NULL,
        revision INTEGER NOT NULL CHECK (revision >= 0),
        world_second INTEGER NOT NULL,
        world_nano INTEGER NOT NULL CHECK (world_nano BETWEEN 0 AND 999999999),
        operation_id TEXT NOT NULL,
        PRIMARY KEY (world_id, revision),
        FOREIGN KEY (world_id, operation_id)
          REFERENCES timeline_operations(world_id, operation_id)
          DEFERRABLE INITIALLY DEFERRED
      )
      """,
    """
      CREATE INDEX IF NOT EXISTS timeline_by_time ON timeline_revisions
        (world_id, world_second, world_nano, revision)
      """,
    """
      CREATE INDEX IF NOT EXISTS timeline_by_operation ON timeline_revisions
        (world_id, operation_id, revision)
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
