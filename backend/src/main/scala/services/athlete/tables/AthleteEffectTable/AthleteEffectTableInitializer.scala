package services.athlete.tables.AthleteEffectTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[athlete] object AthleteEffectTableInitializer:
  private val schema = """
    CREATE TABLE IF NOT EXISTS athlete_effects(
      world_id TEXT NOT NULL, source_kind TEXT NOT NULL, source_id TEXT NOT NULL,
      athlete_id TEXT NOT NULL, revision INTEGER NOT NULL,
      PRIMARY KEY(world_id,source_kind,source_id,athlete_id)
    )
    """
  def initialize(c: Connection): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement())(_.executeUpdate(schema))
    ()
  }
