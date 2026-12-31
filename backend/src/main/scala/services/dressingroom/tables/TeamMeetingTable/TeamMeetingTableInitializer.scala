package services.dressingroom.tables.TeamMeetingTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[dressingroom] object TeamMeetingTableInitializer:
  private val schema = """
    CREATE TABLE IF NOT EXISTS team_meetings (
      world_id TEXT NOT NULL, team_id TEXT NOT NULL, revision INTEGER NOT NULL, payload TEXT NOT NULL,
      PRIMARY KEY(world_id,team_id,revision))
    """
  def initialize(c: Connection): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement())(_.executeUpdate(schema))
    ()
  }
