package services.finance.tables.ClubDecisionTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[finance] object ClubDecisionTableInitializer:
  def initialize(c: Connection): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement()) { st =>
      st.executeUpdate("""CREATE TABLE IF NOT EXISTS club_decisions(
        world_id TEXT NOT NULL, revision INTEGER NOT NULL, season INTEGER NOT NULL,
        payload TEXT NOT NULL, PRIMARY KEY(world_id, revision))""")
      ()
    }
  }
