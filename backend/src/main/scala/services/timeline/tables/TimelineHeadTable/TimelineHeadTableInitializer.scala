package services.timeline.tables.TimelineHeadTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[timeline] object TimelineHeadTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS timeline_head (
        world_id TEXT PRIMARY KEY NOT NULL,
        revision INTEGER NOT NULL CHECK (revision >= -1),
        world_second INTEGER NOT NULL,
        world_nano INTEGER NOT NULL CHECK (world_nano BETWEEN 0 AND 999999999)
      )
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
