package services.matches.tables.MatchVersionTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[matches] object MatchVersionTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS match_versions(
        world_id TEXT NOT NULL, match_id TEXT NOT NULL, revision INTEGER NOT NULL,
        season_id TEXT NOT NULL, home TEXT NOT NULL, away TEXT NOT NULL,
        kickoff_sec INTEGER NOT NULL, kickoff_nano INTEGER NOT NULL, payload TEXT NOT NULL,
        state TEXT NOT NULL CHECK(state IN ('Scheduled','Playing','Finished')),
        PRIMARY KEY(world_id,match_id,revision)
      )
      """,
    "CREATE INDEX IF NOT EXISTS match_season ON match_versions(world_id, season_id, state)",
    "CREATE INDEX IF NOT EXISTS match_calendar ON match_versions(world_id, state, kickoff_sec, kickoff_nano)"
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
