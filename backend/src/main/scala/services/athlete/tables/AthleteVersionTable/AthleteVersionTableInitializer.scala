package services.athlete.tables.AthleteVersionTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[athlete] object AthleteVersionTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS athlete_versions(
        world_id TEXT NOT NULL, athlete_id TEXT NOT NULL, revision INTEGER NOT NULL,
        profile TEXT NOT NULL, attributes TEXT NOT NULL, fitness INTEGER NOT NULL CHECK(fitness BETWEEN 0 AND 100),
        unavailable_until TEXT, PRIMARY KEY(world_id, athlete_id, revision)
      )
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
