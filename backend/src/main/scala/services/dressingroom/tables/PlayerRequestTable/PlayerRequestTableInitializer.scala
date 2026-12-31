package services.dressingroom.tables.PlayerRequestTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[dressingroom] object PlayerRequestTableInitializer:
  private val schema = """
    CREATE TABLE IF NOT EXISTS player_requests (
      world_id TEXT NOT NULL, team_id TEXT NOT NULL, request_id TEXT NOT NULL,
      revision INTEGER NOT NULL, payload TEXT NOT NULL,
      PRIMARY KEY(world_id,team_id,request_id,revision))
    """
  def initialize(c: Connection): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement())(_.executeUpdate(schema))
    ()
  }
