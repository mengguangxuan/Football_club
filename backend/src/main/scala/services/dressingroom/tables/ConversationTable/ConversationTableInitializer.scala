package services.dressingroom.tables.ConversationTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[dressingroom] object ConversationTableInitializer:
  private val schema = """
    CREATE TABLE IF NOT EXISTS coach_conversations (
      world_id TEXT NOT NULL, team_id TEXT NOT NULL, revision INTEGER NOT NULL, payload TEXT NOT NULL,
      PRIMARY KEY(world_id,team_id,revision))
    """
  def initialize(c: Connection): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement())(_.executeUpdate(schema))
    ()
  }
