package services.training.tables.TrainingTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[training] object TrainingTableInitializer:
  private val schema = """
    CREATE TABLE IF NOT EXISTS training_versions (
      world_id TEXT NOT NULL, training_id TEXT NOT NULL, revision INTEGER NOT NULL, payload TEXT NOT NULL,
      PRIMARY KEY(world_id,training_id,revision))
    """
  def initialize(c: Connection): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement())(_.executeUpdate(schema))
    ()
  }
