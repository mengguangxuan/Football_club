package services.squad.tables.TeamVersionTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[squad] object TeamVersionTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS team_versions(
        world_id TEXT NOT NULL, team_id TEXT NOT NULL, revision INTEGER NOT NULL, payload TEXT NOT NULL,
        PRIMARY KEY(world_id, team_id, revision)
      )
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
