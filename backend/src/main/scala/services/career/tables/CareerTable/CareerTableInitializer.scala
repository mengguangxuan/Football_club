package services.career.tables.CareerTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[career] object CareerTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS football_careers (
        world_id TEXT PRIMARY KEY NOT NULL,
        owner_id TEXT NOT NULL UNIQUE,
        seed INTEGER NOT NULL,
        opening_id TEXT,
        format_version INTEGER NOT NULL CHECK(format_version > 0)
      )
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
