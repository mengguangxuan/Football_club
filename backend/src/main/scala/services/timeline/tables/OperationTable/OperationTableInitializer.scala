package services.timeline.tables.OperationTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[timeline] object OperationTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS timeline_operations (
        world_id TEXT NOT NULL,
        operation_id TEXT NOT NULL,
        request_key TEXT NOT NULL,
        first_revision INTEGER NOT NULL CHECK (first_revision >= 0),
        last_revision INTEGER NOT NULL CHECK (last_revision >= first_revision),
        receipt TEXT NOT NULL,
        PRIMARY KEY (world_id, operation_id),
        FOREIGN KEY (world_id) REFERENCES timeline_head(world_id)
      )
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
