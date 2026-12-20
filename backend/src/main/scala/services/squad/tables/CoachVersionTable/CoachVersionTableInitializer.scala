package services.squad.tables.CoachVersionTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[squad] object CoachVersionTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS coach_versions(
        world_id TEXT NOT NULL, coach_id TEXT NOT NULL, revision INTEGER NOT NULL, payload TEXT NOT NULL,
        PRIMARY KEY(world_id, coach_id, revision)
      )
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
