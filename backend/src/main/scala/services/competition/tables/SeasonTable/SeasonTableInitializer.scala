package services.competition.tables.SeasonTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[competition] object SeasonTableInitializer:
  private val schema = """
    CREATE TABLE IF NOT EXISTS seasons(
      world_id TEXT NOT NULL, season_id TEXT NOT NULL, revision INTEGER NOT NULL,
      payload TEXT NOT NULL, PRIMARY KEY(world_id,season_id)
    )
    """
  def initialize(c: Connection): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement())(_.executeUpdate(schema))
    ()
  }
