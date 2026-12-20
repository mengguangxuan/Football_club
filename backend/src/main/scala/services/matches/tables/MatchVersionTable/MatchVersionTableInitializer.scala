package services.matches.tables.MatchVersionTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[matches] object MatchVersionTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS match_versions(
        world_id TEXT NOT NULL, match_id TEXT NOT NULL, revision INTEGER NOT NULL,
        state TEXT NOT NULL CHECK(state IN ('Scheduled','Playing','Finished')),
        PRIMARY KEY(world_id,match_id,revision)
      )
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
